package cn.iocoder.flymo.module.flymoo.framework.flowable;

import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.LaunchProcessCreateReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.LaunchTargetDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.CompleteTaskReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.LaunchTaskPageReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.LaunchTaskRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.NodePlanSaveReqDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.process.LaunchProcessDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchNodePlanDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.process.LaunchProcessMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchNodePlanMapper;
import cn.iocoder.flymo.module.flymoo.enums.NodeCodeConstants;
import cn.iocoder.flymo.module.flymoo.enums.NodeDecisionConstants;
import cn.iocoder.flymo.module.flymoo.service.process.LaunchProcessServiceImpl;
import cn.iocoder.flymo.module.flymoo.service.task.LaunchNodePlanServiceImpl;
import cn.iocoder.flymo.module.flymoo.service.task.LaunchTaskServiceImpl;
import jakarta.annotation.Resource;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.TaskService;
import org.flowable.task.api.Task;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.jdbc.Sql;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 005 节点计划闭环测试：TASK_CREATED 自动补建计划行（planningEnabled）+ 同节点重做不重复建行
 * + 保存幂等 + 列表逾期查询时计算（过去逾期 / 未来不逾期）。
 */
@Sql(scripts = "/sql/create_tables.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
@Sql(scripts = "/sql/clean.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
public class LaunchNodePlanFlowableTest extends BaseFlymooFlowableUnitTest {

    @Resource
    private RepositoryService repositoryService;
    @Resource
    private TaskService flowableTaskService;

    @Resource
    private LaunchProcessServiceImpl processService;
    @Resource
    private LaunchTaskServiceImpl taskService;
    @Resource
    private LaunchNodePlanServiceImpl nodePlanService;

    @Resource
    private LaunchProcessMapper processMapper;
    @Resource
    private LaunchNodePlanMapper nodePlanMapper;

    private final List<String> deploymentIds = new ArrayList<>();

    @BeforeEach
    public void setUp() {
        mockFlowableBackedServices(repositoryService);
        deploymentIds.add(repositoryService.createDeployment()
                .addClasspathResource("bpmn/flymoo-test-plan.bpmn20.xml").deploy().getId());
    }

    @AfterEach
    public void tearDown() {
        deploymentIds.forEach(id -> repositoryService.deleteDeployment(id, true));
    }

    private LaunchProcessCreateReqDTO buildCreateReq(String businessKey) {
        LaunchProcessCreateReqDTO req = new LaunchProcessCreateReqDTO();
        req.setBusinessKey(businessKey);
        req.setDevelopYear("2026");
        req.setSeason("夏");
        req.setMainPlatform("TAOBAO");
        req.setKeyStyle(false);
        req.setSampleDeliveryStartTime(LocalDateTime.of(2026, 11, 20, 10, 0));
        req.setAssignees(Map.of("sampleDeliveryAssignee", "1"));
        req.setStylingPlanReviewerIds(List.of(3L, 4L));
        req.setPageReviewerIds(List.of(5L));
        LaunchTargetDTO target = new LaunchTargetDTO();
        target.setPlatformCode("TAOBAO");
        target.setAssignee(6L);
        target.setDeadline(LocalDateTime.of(2026, 12, 1, 0, 0));
        req.setLaunchTargets(List.of(target));
        req.setNeedStillImageColorCorrection(true);
        req.setNeedVideoScriptProduction(false);
        return req;
    }

    private Task firstTask(Long processId) {
        LaunchProcessDO process = processMapper.selectById(processId);
        List<Task> tasks = flowableTaskService.createTaskQuery()
                .processInstanceId(process.getProcessInstanceId()).list();
        assertEquals(1, tasks.size());
        return tasks.get(0);
    }

    private CompleteTaskReqDTO buildCompleteReq(String taskId) {
        CompleteTaskReqDTO req = new CompleteTaskReqDTO();
        req.setTaskId(taskId);
        req.setDecision(NodeDecisionConstants.APPROVE);
        return req;
    }

    private NodePlanSaveReqDTO buildSaveReq(Long processId, String nodeCode, LocalDateTime end) {
        NodePlanSaveReqDTO req = new NodePlanSaveReqDTO();
        req.setProcessId(processId);
        NodePlanSaveReqDTO.NodePlanItemDTO item = new NodePlanSaveReqDTO.NodePlanItemDTO();
        item.setNodeCode(nodeCode);
        item.setPlanStartTime(LocalDateTime.of(2026, 11, 20, 10, 0));
        item.setPlanEndTime(end);
        item.setPlanDuration(60);
        req.setPlans(List.of(item));
        return req;
    }

    private LaunchTaskRespDTO pageFirst(Long userId, String nodeCode) {
        LaunchTaskPageReqDTO pageReq = new LaunchTaskPageReqDTO();
        pageReq.setNodeCode(nodeCode);
        PageResult<LaunchTaskRespDTO> page = taskService.getTaskPage(userId, pageReq);
        assertEquals(1, page.getTotal());
        return page.getList().get(0);
    }

    @Test
    public void testTaskCreated_autoCreatePlan() {
        Long processId = processService.create(1L, buildCreateReq("BK-PLAN-001"));

        // planningEnabled=true 节点：任务创建即补建计划行，默认 start/end=now、duration=0
        LaunchNodePlanDO plan = nodePlanMapper.selectByProcessAndNode(processId, NodeCodeConstants.SAMPLE_DELIVERY);
        assertNotNull(plan);
        assertNotNull(plan.getPlanStartTime());
        assertNotNull(plan.getPlanEndTime());
        assertEquals(0, plan.getPlanDuration());
        assertEquals(1, nodePlanMapper.selectListByProcessId(processId).size());
    }

    @Test
    public void testTaskCreated_sameNodeRedo_noDuplicate() {
        Long processId = processService.create(1L, buildCreateReq("BK-PLAN-002"));
        LaunchNodePlanDO before = nodePlanMapper.selectByProcessAndNode(processId, NodeCodeConstants.SAMPLE_DELIVERY);
        assertNotNull(before);

        // 完成首办 → 同节点重做任务再次 TASK_CREATED：不重复建行、不覆盖已维护的计划
        Task first = firstTask(processId);
        taskService.completeTask(1L, buildCompleteReq(first.getId()));
        Task redo = firstTask(processId);
        assertNotEquals(first.getId(), redo.getId());
        assertEquals(NodeCodeConstants.SAMPLE_DELIVERY, redo.getFormKey());

        List<LaunchNodePlanDO> plans = nodePlanMapper.selectListByProcessId(processId);
        assertEquals(1, plans.size());
        assertEquals(before.getId(), plans.get(0).getId());
        assertEquals(before.getPlanEndTime(), plans.get(0).getPlanEndTime());
    }

    @Test
    public void testTaskCreated_planningDisabled_noPlan() {
        Long processId = processService.create(1L, buildCreateReq("BK-PLAN-003"));
        // 推进到 CONFIRM_SAMPLE（无 planningEnabled）：不建计划行
        taskService.completeTask(1L, buildCompleteReq(firstTask(processId).getId()));
        taskService.completeTask(1L, buildCompleteReq(firstTask(processId).getId()));
        Task confirm = firstTask(processId);
        assertEquals(NodeCodeConstants.CONFIRM_SAMPLE, confirm.getFormKey());

        assertNull(nodePlanMapper.selectByProcessAndNode(processId, NodeCodeConstants.CONFIRM_SAMPLE));
        assertEquals(1, nodePlanMapper.selectListByProcessId(processId).size());
    }

    @Test
    public void testSave_idempotentAndOverdueComputed() {
        Long processId = processService.create(1L, buildCreateReq("BK-PLAN-004"));

        // 1. 计划结束时间在未来：不逾期
        LocalDateTime future = LocalDateTime.now().plusDays(3).withNano(0);
        nodePlanService.saveNodePlans(buildSaveReq(processId, NodeCodeConstants.SAMPLE_DELIVERY, future));
        nodePlanService.saveNodePlans(buildSaveReq(processId, NodeCodeConstants.SAMPLE_DELIVERY, future));
        assertEquals(1, nodePlanMapper.selectListByProcessId(processId).size());
        LaunchTaskRespDTO resp = pageFirst(1L, NodeCodeConstants.SAMPLE_DELIVERY);
        assertEquals(future, resp.getPlanEndTime());
        assertEquals(false, resp.getOverdue());

        // 2. 修改计划结束时间到过去：列表逾期标识随之变化（查询时计算，不落冗余字段）
        LocalDateTime past = LocalDateTime.now().minusDays(1).withNano(0);
        nodePlanService.saveNodePlans(buildSaveReq(processId, NodeCodeConstants.SAMPLE_DELIVERY, past));
        resp = pageFirst(1L, NodeCodeConstants.SAMPLE_DELIVERY);
        assertEquals(past, resp.getPlanEndTime());
        assertEquals(true, resp.getOverdue());

        // 3. 无计划行的节点：planEndTime=null、不逾期
        taskService.completeTask(1L, buildCompleteReq(firstTask(processId).getId()));
        taskService.completeTask(1L, buildCompleteReq(firstTask(processId).getId()));
        resp = pageFirst(1L, NodeCodeConstants.CONFIRM_SAMPLE);
        assertNull(resp.getPlanEndTime());
        assertEquals(false, resp.getOverdue());
    }

}