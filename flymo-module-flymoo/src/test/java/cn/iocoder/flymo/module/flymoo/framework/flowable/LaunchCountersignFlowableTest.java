package cn.iocoder.flymo.module.flymoo.framework.flowable;

import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.LaunchProcessCreateReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.LaunchTargetDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.CompleteTaskReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.CountersignInfoDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.LaunchTaskDetailRespDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.process.LaunchProcessDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchTaskRecordDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.process.LaunchProcessMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchTaskRecordMapper;
import cn.iocoder.flymo.module.flymoo.enums.NodeCodeConstants;
import cn.iocoder.flymo.module.flymoo.enums.NodeDecisionConstants;
import cn.iocoder.flymo.module.flymoo.service.process.LaunchProcessServiceImpl;
import cn.iocoder.flymo.module.flymoo.service.task.LaunchTaskServiceImpl;
import jakarta.annotation.Resource;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.task.api.Task;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.jdbc.Sql;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * 012 会签与多实例聚合集成测试：真实 Flowable 引擎 + H2 + 多实例 BPMN 夹具。
 *
 * <p>覆盖：顺序会签仅末人写 stylingPlanReviewAllApproved；并行会签活跃任务数==1 判末人写
 * pageReviewAllApproved / manualPageReviewAllApproved；任一 RETURN → 聚合 false 走驳回连线；
 * 整改重做新一轮只统计新记录（旧周期不污染）；视频审核通过 videoReviewApproved 即时可读。</p>
 *
 * <p>多实例办理人由 candidate-invoker mock 返回的有序集合决定（芋道自定义 MI 行为据此展开实例，
 * 每个实例 assignee = 集合对应元素），与会签人列表变量保持一致。</p>
 */
@Sql(scripts = "/sql/create_tables.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
@Sql(scripts = "/sql/clean.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
public class LaunchCountersignFlowableTest extends BaseFlymooFlowableUnitTest {

    @Resource
    private RepositoryService repositoryService;
    @Resource
    private RuntimeService runtimeService;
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

    private final List<String> deploymentIds = new ArrayList<>();

    @BeforeEach
    public void setUp() {
        mockFlowableBackedServices(repositoryService);
    }

    @AfterEach
    public void tearDown() {
        deploymentIds.forEach(id -> repositoryService.deleteDeployment(id, true));
    }

    private void deploy(String resource) {
        deploymentIds.add(repositoryService.createDeployment().addClasspathResource(resource).deploy().getId());
    }

    private void stubReviewers(Long... ids) {
        when(taskCandidateInvoker.calculateUsersByTask(any())).thenReturn(new LinkedHashSet<>(List.of(ids)));
    }

    private Long createProcess(String businessKey, List<Long> stylingReviewers, List<Long> pageReviewers) {
        LaunchProcessCreateReqDTO req = new LaunchProcessCreateReqDTO();
        req.setBusinessKey(businessKey);
        req.setDevelopYear("2026");
        req.setSeason("夏");
        req.setMainPlatform("TAOBAO");
        req.setKeyStyle(false);
        req.setSampleDeliveryStartTime(LocalDateTime.of(2026, 11, 20, 10, 0));
        req.setAssignees(Map.of());
        req.setStylingPlanReviewerIds(stylingReviewers);
        req.setPageReviewerIds(pageReviewers);
        LaunchTargetDTO target = new LaunchTargetDTO();
        target.setPlatformCode("TAOBAO");
        target.setAssignee(6L);
        target.setDeadline(LocalDateTime.of(2026, 12, 1, 0, 0));
        req.setLaunchTargets(List.of(target));
        req.setNeedStillImageColorCorrection(true);
        req.setNeedVideoScriptProduction(false);
        return processService.create(1L, req);
    }

    private String procInstId(Long processId) {
        LaunchProcessDO process = processMapper.selectById(processId);
        return process.getProcessInstanceId();
    }

    private List<Task> activeTasks(String procInstId) {
        return flowableTaskService.createTaskQuery().processInstanceId(procInstId).list();
    }

    private Task taskByAssignee(String procInstId, String assignee) {
        return activeTasks(procInstId).stream()
                .filter(t -> assignee.equals(t.getAssignee())).findFirst().orElseThrow();
    }

    private Long operatorId(Task task) {
        String assignee = task.getAssignee();
        return assignee == null || assignee.isBlank() ? 1L : Long.valueOf(assignee);
    }

    private CompleteTaskReqDTO completeReq(String taskId, String decision) {
        CompleteTaskReqDTO req = new CompleteTaskReqDTO();
        req.setTaskId(taskId);
        req.setDecision(decision);
        req.setComment("意见");
        return req;
    }

    // ========== 场景 1：顺序会签仅末人写聚合 ==========

    @Test
    public void testSequential_onlyLastReviewerWritesAllApproved() {
        deploy("bpmn/flymoo-test-styling-plan-review.bpmn20.xml");
        stubReviewers(3L, 4L);
        Long processId = createProcess("BK-CS-SEQ-001", List.of(3L, 4L), List.of(5L));
        String procInstId = procInstId(processId);

        Task first = activeTasks(procInstId).get(0);
        assertEquals(NodeCodeConstants.STYLING_PLAN_REVIEW, first.getFormKey());
        assertEquals("3", first.getAssignee());
        assertNull(runtimeService.getVariable(procInstId, "stylingPlanReviewAllApproved"));

        // 第一人（非末人）通过：不写聚合变量
        taskService.completeTask(3L, completeReq(first.getId(), NodeDecisionConstants.APPROVE));
        assertNull(runtimeService.getVariable(procInstId, "stylingPlanReviewAllApproved"));

        // 末人（列表最后一个元素 4）通过：写聚合 true
        Task last = activeTasks(procInstId).get(0);
        assertEquals("4", last.getAssignee());
        taskService.completeTask(4L, completeReq(last.getId(), NodeDecisionConstants.APPROVE));
        assertEquals(true, runtimeService.getVariable(procInstId, "stylingPlanReviewAllApproved"));
        assertEquals(NodeCodeConstants.COPY_OUTPUT, activeTasks(procInstId).get(0).getFormKey());
    }

    // ========== 场景 2：并行会签活跃任务数==1 判末人 ==========

    @Test
    public void testParallel_lastCompletingTaskWritesAllApproved() {
        deploy("bpmn/flymoo-test-page-review.bpmn20.xml");
        stubReviewers(5L, 6L);
        Long processId = createProcess("BK-CS-PAR-001", List.of(3L), List.of(5L, 6L));
        String procInstId = procInstId(processId);

        assertEquals(2, activeTasks(procInstId).size());
        assertNull(runtimeService.getVariable(procInstId, "pageReviewAllApproved"));

        // 完成其一：仍有活跃任务，聚合变量不存在
        Task t5 = taskByAssignee(procInstId, "5");
        taskService.completeTask(5L, completeReq(t5.getId(), NodeDecisionConstants.APPROVE));
        assertEquals(1, activeTasks(procInstId).size());
        assertNull(runtimeService.getVariable(procInstId, "pageReviewAllApproved"));

        // 最后完成的任务（活跃数==1）：写聚合 true
        Task t6 = activeTasks(procInstId).get(0);
        assertEquals("6", t6.getAssignee());
        taskService.completeTask(6L, completeReq(t6.getId(), NodeDecisionConstants.APPROVE));
        assertEquals(true, runtimeService.getVariable(procInstId, "pageReviewAllApproved"));
        assertEquals(NodeCodeConstants.COPY_OUTPUT, activeTasks(procInstId).get(0).getFormKey());
    }

    @Test
    public void testManualPageReview_parallelWritesManualAggregate() {
        deploy("bpmn/flymoo-test-manual-page-review.bpmn20.xml");
        stubReviewers(7L, 8L);
        Long processId = createProcess("BK-CS-MAN-001", List.of(3L), List.of(5L));
        String procInstId = procInstId(processId);
        runtimeService.setVariable(procInstId, "manualPageReviewerIds", List.of(7L, 8L));

        assertEquals(2, activeTasks(procInstId).size());
        taskService.completeTask(7L, completeReq(taskByAssignee(procInstId, "7").getId(), NodeDecisionConstants.APPROVE));
        assertNull(runtimeService.getVariable(procInstId, "manualPageReviewAllApproved"));
        taskService.completeTask(8L, completeReq(taskByAssignee(procInstId, "8").getId(), NodeDecisionConstants.APPROVE));
        assertEquals(true, runtimeService.getVariable(procInstId, "manualPageReviewAllApproved"));
    }

    // ========== 场景 3：任一 RETURN → 聚合 false ==========

    @Test
    public void testSequential_nonLastReturn_aggregateFalse() {
        deploy("bpmn/flymoo-test-styling-plan-review.bpmn20.xml");
        stubReviewers(3L, 4L);
        Long processId = createProcess("BK-CS-SEQ-RET-001", List.of(3L, 4L), List.of(5L));
        String procInstId = procInstId(processId);

        // 第一人驳回（非末人，不写聚合）
        taskService.completeTask(3L, completeReq(activeTasks(procInstId).get(0).getId(),
                NodeDecisionConstants.RETURN_STYLING_PLAN_OUTPUT));
        assertNull(runtimeService.getVariable(procInstId, "stylingPlanReviewAllApproved"));

        // 末人通过，但本轮存在驳回 → 聚合 false，走驳回连线至整改
        taskService.completeTask(4L, completeReq(activeTasks(procInstId).get(0).getId(), NodeDecisionConstants.APPROVE));
        assertEquals(false, runtimeService.getVariable(procInstId, "stylingPlanReviewAllApproved"));
        assertEquals(NodeCodeConstants.STYLING_PLAN_OUTPUT, activeTasks(procInstId).get(0).getFormKey());
    }

    @Test
    public void testSequential_lastReturn_aggregateFalse() {
        deploy("bpmn/flymoo-test-styling-plan-review.bpmn20.xml");
        stubReviewers(3L, 4L);
        Long processId = createProcess("BK-CS-SEQ-RET-002", List.of(3L, 4L), List.of(5L));
        String procInstId = procInstId(processId);

        taskService.completeTask(3L, completeReq(activeTasks(procInstId).get(0).getId(), NodeDecisionConstants.APPROVE));
        taskService.completeTask(4L, completeReq(activeTasks(procInstId).get(0).getId(),
                NodeDecisionConstants.RETURN_STYLING_PLAN_OUTPUT));
        assertEquals(false, runtimeService.getVariable(procInstId, "stylingPlanReviewAllApproved"));
        assertEquals(NodeCodeConstants.STYLING_PLAN_OUTPUT, activeTasks(procInstId).get(0).getFormKey());
    }

    @Test
    public void testParallel_anyReturn_aggregateFalse() {
        deploy("bpmn/flymoo-test-page-review.bpmn20.xml");
        stubReviewers(5L, 6L);
        Long processId = createProcess("BK-CS-PAR-RET-001", List.of(3L), List.of(5L, 6L));
        String procInstId = procInstId(processId);

        taskService.completeTask(5L, completeReq(taskByAssignee(procInstId, "5").getId(),
                NodeDecisionConstants.RETURN_PAGE_PRODUCTION_ASSIGN));
        assertNull(runtimeService.getVariable(procInstId, "pageReviewAllApproved"));
        taskService.completeTask(6L, completeReq(activeTasks(procInstId).get(0).getId(), NodeDecisionConstants.APPROVE));
        assertEquals(false, runtimeService.getVariable(procInstId, "pageReviewAllApproved"));
        assertEquals(NodeCodeConstants.PAGE_PRODUCTION_ASSIGN, activeTasks(procInstId).get(0).getFormKey());
    }

    // ========== 场景 4：整改重做周期隔离 ==========

    @Test
    public void testSequential_reworkNewRound_onlyCountsNewRecords() {
        deploy("bpmn/flymoo-test-styling-plan-review.bpmn20.xml");
        stubReviewers(3L, 4L);
        Long processId = createProcess("BK-CS-SEQ-CYCLE-001", List.of(3L, 4L), List.of(5L));
        String procInstId = procInstId(processId);

        // 第一轮：3 通过、4 驳回 → false → 整改
        taskService.completeTask(3L, completeReq(activeTasks(procInstId).get(0).getId(), NodeDecisionConstants.APPROVE));
        taskService.completeTask(4L, completeReq(activeTasks(procInstId).get(0).getId(),
                NodeDecisionConstants.RETURN_STYLING_PLAN_OUTPUT));
        assertEquals(false, runtimeService.getVariable(procInstId, "stylingPlanReviewAllApproved"));

        // 整改完成 → 回到会签节点开启第二轮
        Task rework = activeTasks(procInstId).get(0);
        assertEquals(NodeCodeConstants.STYLING_PLAN_OUTPUT, rework.getFormKey());
        taskService.completeTask(operatorId(rework), completeReq(rework.getId(), NodeDecisionConstants.APPROVE));

        // 第二轮：3、4 均通过 → true（旧周期 RETURN 不污染）
        Task r2first = activeTasks(procInstId).get(0);
        assertEquals("3", r2first.getAssignee());
        taskService.completeTask(3L, completeReq(r2first.getId(), NodeDecisionConstants.APPROVE));
        Task r2last = activeTasks(procInstId).get(0);
        assertEquals("4", r2last.getAssignee());
        taskService.completeTask(4L, completeReq(r2last.getId(), NodeDecisionConstants.APPROVE));
        assertEquals(true, runtimeService.getVariable(procInstId, "stylingPlanReviewAllApproved"));

        // 历史记录共 4 条（两轮各 2 条），聚合仅取本轮最近 2 条
        List<LaunchTaskRecordDO> records = recordMapper.selectListByProcessIdAndNodeCode(
                processId, NodeCodeConstants.STYLING_PLAN_REVIEW);
        assertEquals(4, records.size());
    }

    @Test
    public void testParallel_reworkNewRound_onlyCountsNewRecords() {
        deploy("bpmn/flymoo-test-page-review.bpmn20.xml");
        stubReviewers(5L, 6L);
        Long processId = createProcess("BK-CS-PAR-CYCLE-001", List.of(3L), List.of(5L, 6L));
        String procInstId = procInstId(processId);

        // 第一轮：5 驳回、6 通过 → false → 整改
        taskService.completeTask(5L, completeReq(taskByAssignee(procInstId, "5").getId(),
                NodeDecisionConstants.RETURN_PAGE_PRODUCTION_ASSIGN));
        taskService.completeTask(6L, completeReq(activeTasks(procInstId).get(0).getId(), NodeDecisionConstants.APPROVE));
        assertEquals(false, runtimeService.getVariable(procInstId, "pageReviewAllApproved"));

        Task rework = activeTasks(procInstId).get(0);
        assertEquals(NodeCodeConstants.PAGE_PRODUCTION_ASSIGN, rework.getFormKey());
        taskService.completeTask(operatorId(rework), completeReq(rework.getId(), NodeDecisionConstants.APPROVE));

        // 第二轮：5、6 均通过 → true
        assertEquals(2, activeTasks(procInstId).size());
        taskService.completeTask(5L, completeReq(taskByAssignee(procInstId, "5").getId(), NodeDecisionConstants.APPROVE));
        taskService.completeTask(6L, completeReq(activeTasks(procInstId).get(0).getId(), NodeDecisionConstants.APPROVE));
        assertEquals(true, runtimeService.getVariable(procInstId, "pageReviewAllApproved"));
        assertEquals(4, recordMapper.selectListByProcessIdAndNodeCode(
                processId, NodeCodeConstants.PAGE_REVIEW).size());
    }

    // ========== 场景 5：视频审核通过即时可读 ==========

    @Test
    public void testVideoReview_approveImmediatelyReadable() {
        deploy("bpmn/flymoo-test-video-review.bpmn20.xml");
        stubReviewers(1L);
        Long processId = createProcess("BK-CS-VIDEO-001", List.of(3L), List.of(5L));
        String procInstId = procInstId(processId);

        Task video = activeTasks(procInstId).get(0);
        assertEquals(NodeCodeConstants.VIDEO_REVIEW, video.getFormKey());
        assertNull(runtimeService.getVariable(procInstId, "videoReviewApproved"));

        taskService.completeTask(operatorId(video), completeReq(video.getId(), NodeDecisionConstants.APPROVE));
        assertEquals(true, runtimeService.getVariable(procInstId, "videoReviewApproved"));
        assertEquals(NodeCodeConstants.COPY_OUTPUT, activeTasks(procInstId).get(0).getFormKey());
    }

    @Test
    public void testVideoReview_returnDoesNotApprove() {
        deploy("bpmn/flymoo-test-video-review.bpmn20.xml");
        stubReviewers(1L);
        Long processId = createProcess("BK-CS-VIDEO-002", List.of(3L), List.of(5L));
        String procInstId = procInstId(processId);

        Task video = activeTasks(procInstId).get(0);
        taskService.completeTask(operatorId(video), completeReq(video.getId(), NodeDecisionConstants.RETURN_VIDEO_PRODUCTION));
        assertNotEquals(true, runtimeService.getVariable(procInstId, "videoReviewApproved"));
    }

    // ========== 会签任务详情读模型（供前端面板） ==========

    @Test
    public void testTaskDetail_countersignReadModel() {
        deploy("bpmn/flymoo-test-styling-plan-review.bpmn20.xml");
        stubReviewers(3L, 4L);
        Long processId = createProcess("BK-CS-DETAIL-001", List.of(3L, 4L), List.of(5L));
        String procInstId = procInstId(processId);

        Task first = activeTasks(procInstId).get(0);
        CountersignInfoDTO before = taskService.getTaskDetail(3L, first.getId()).getCountersign();
        assertNotNull(before);
        assertEquals("SEQUENTIAL", before.getMode());
        assertEquals(List.of(3L, 4L), before.getReviewerIds());
        assertEquals(2, before.getTotal());
        assertEquals(0, before.getCompleted());
        assertNull(before.getAllApproved());
        assertTrue(before.getRecords().isEmpty());

        taskService.completeTask(3L, completeReq(first.getId(), NodeDecisionConstants.APPROVE));
        Task last = activeTasks(procInstId).get(0);
        LaunchTaskDetailRespDTO detail = taskService.getTaskDetail(4L, last.getId());
        CountersignInfoDTO after = detail.getCountersign();
        assertEquals(1, after.getCompleted());
        assertEquals(1, after.getRecords().size());
        assertEquals(3L, after.getRecords().get(0).getOperatorId());
        assertEquals(NodeDecisionConstants.APPROVE, after.getRecords().get(0).getDecision());
    }

}