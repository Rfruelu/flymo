package cn.iocoder.flymo.module.flymoo.framework.flowable;

import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.LaunchProcessCreateReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.LaunchTargetDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.CompleteTaskReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.LaunchTaskDetailRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.NodeOutputItemDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.process.LaunchProcessDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchNodeOutputDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchTaskRecordDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.process.LaunchProcessMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchNodeOutputMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchTaskRecordMapper;
import cn.iocoder.flymo.module.flymoo.enums.LaunchProcessStatusEnum;
import cn.iocoder.flymo.module.flymoo.enums.NodeCodeConstants;
import cn.iocoder.flymo.module.flymoo.enums.NodeDecisionConstants;
import cn.iocoder.flymo.module.flymoo.service.process.LaunchProcessServiceImpl;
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
 * 003 组件输出落库闭环测试：完成任务自动汇总输出（upsert）+ 重做覆盖 + 任务详情回显。
 *
 * <p>测试流程为同节点两段任务（首办 + 重做），覆盖「同键覆盖不新增、task_id 刷新、
 * 款式范围 ALL→0 / 指定款式、formData 快照、详情 outputs 回显」。</p>
 */
@Sql(scripts = "/sql/create_tables.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
@Sql(scripts = "/sql/clean.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
public class LaunchNodeOutputFlowableTest extends BaseFlymooFlowableUnitTest {

    @Resource
    private RepositoryService repositoryService;
    @Resource
    private TaskService flowableTaskService;

    @Resource
    private LaunchProcessServiceImpl processService;
    @Resource
    private LaunchTaskServiceImpl taskService;

    @Resource
    private LaunchProcessMapper processMapper;
    @Resource
    private LaunchTaskRecordMapper recordMapper;
    @Resource
    private LaunchNodeOutputMapper nodeOutputMapper;

    private final List<String> deploymentIds = new ArrayList<>();

    @BeforeEach
    public void setUp() {
        mockFlowableBackedServices(repositoryService);
        deploymentIds.add(repositoryService.createDeployment()
                .addClasspathResource("bpmn/flymoo-test-output.bpmn20.xml").deploy().getId());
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

    private NodeOutputItemDTO buildOutput(Long styleId, String outputCode, Object content) {
        NodeOutputItemDTO item = new NodeOutputItemDTO();
        item.setStyleId(styleId);
        item.setOutputCode(outputCode);
        item.setDataType("ImageAsset[]");
        item.setContent(content);
        return item;
    }

    @Test
    public void testCompleteWithOutputs_upsertAndEcho() {
        Long processId = processService.create(1L, buildCreateReq("BK-OUT-001"));
        Task first = firstTask(processId);

        // 1. 办理前详情：无已保存输出与表单数据
        LaunchTaskDetailRespDTO before = taskService.getTaskDetail(1L, first.getId());
        assertTrue(before.getOutputs().isEmpty());
        assertTrue(before.getFormData().isEmpty());

        // 2. 完成任务：formData + outputs（2 张图）同事务落库
        CompleteTaskReqDTO req = buildCompleteReq(first.getId());
        req.setFormData(Map.of("remark", "首次提交"));
        req.setOutputs(List.of(buildOutput(0L, "images", List.of(
                Map.of("materialId", 11, "url", "http://oss/a.png", "name", "a.png"),
                Map.of("materialId", 12, "url", "http://oss/b.png", "name", "b.png")))));
        taskService.completeTask(1L, req);

        List<LaunchNodeOutputDO> outputs = nodeOutputMapper.selectListByProcessAndNode(
                processId, NodeCodeConstants.SAMPLE_DELIVERY);
        assertEquals(1, outputs.size());
        assertEquals("ImageAsset[]", outputs.get(0).getDataType());
        assertEquals(first.getId(), outputs.get(0).getTaskId());
        assertEquals(0L, outputs.get(0).getStyleId());
        assertEquals(2, ((List<?>) outputs.get(0).getContent()).size());

        List<LaunchTaskRecordDO> records = recordMapper.selectListByProcessIdAndNodeCode(
                processId, NodeCodeConstants.SAMPLE_DELIVERY);
        assertEquals(1, records.size());
        assertEquals(Map.of("remark", "首次提交"), records.get(0).getFormData());

        // 3. 重做任务详情：回显 formData + outputs 快照
        Task redo = firstTask(processId);
        assertNotEquals(first.getId(), redo.getId());
        LaunchTaskDetailRespDTO detail = taskService.getTaskDetail(1L, redo.getId());
        assertEquals(Map.of("remark", "首次提交"), detail.getFormData());
        assertEquals(1, detail.getOutputs().size());
        NodeOutputItemDTO echo = detail.getOutputs().get(0);
        assertEquals("images", echo.getOutputCode());
        assertEquals("ImageAsset[]", echo.getDataType());
        assertEquals(0L, echo.getStyleId());
        assertEquals(2, ((List<?>) echo.getContent()).size());

        // 4. 重做提交：同键覆盖（content 刷新 + task_id 最新），指定款式新增独立行
        CompleteTaskReqDTO redoReq = buildCompleteReq(redo.getId());
        redoReq.setOutputs(List.of(
                buildOutput(0L, "images", List.of(Map.of("url", "http://oss/c.png", "name", "c.png"))),
                buildOutput(88L, "images", List.of(Map.of("url", "http://oss/d.png", "name", "d.png")))));
        taskService.completeTask(1L, redoReq);

        assertEquals(2, nodeOutputMapper.selectListByProcessAndNode(
                processId, NodeCodeConstants.SAMPLE_DELIVERY).size());
        LaunchNodeOutputDO flowLevel = nodeOutputMapper.selectByUnique(
                processId, NodeCodeConstants.SAMPLE_DELIVERY, 0L, "images");
        assertEquals(redo.getId(), flowLevel.getTaskId());
        assertEquals(1, ((List<?>) flowLevel.getContent()).size());
        LaunchNodeOutputDO styleLevel = nodeOutputMapper.selectByUnique(
                processId, NodeCodeConstants.SAMPLE_DELIVERY, 88L, "images");
        assertNotNull(styleLevel);
        assertEquals(redo.getId(), styleLevel.getTaskId());

        // 5. 流程结束 → 业务主表 COMPLETED
        assertEquals(LaunchProcessStatusEnum.COMPLETED.getStatus(),
                processMapper.selectById(processId).getStatus());
    }

}