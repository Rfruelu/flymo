package cn.iocoder.flymo.module.flymoo.framework.flowable;

import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.LaunchProcessCreateReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.LaunchTargetDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.CompleteTaskReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.LaunchTaskDetailRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.PlatformDecisionDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.process.LaunchProcessDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchPlatformReviewDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.process.LaunchProcessMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchPlatformReviewMapper;
import cn.iocoder.flymo.module.flymoo.enums.BranchTypeEnum;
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
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import static cn.iocoder.flymo.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.TASK_FROZEN;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * 013 平台上新多实例与视频冻结解锁集成测试：真实 Flowable 引擎 + H2 + 平台 MI BPMN 夹具。
 *
 * <p>覆盖：TASK_CREATED 按 launchTargets/manualLaunchTargets 预建平台审核行（branch_type 隔离）；
 * 末平台（活跃任务数==1）写 productLaunchAllApproved / manualProductLaunchAllApproved；
 * 视频未审 APPROVE → TASK_FROZEN、RETURN 可用，视频通过后同一任务解锁（不重建）；
 * 任平台 RETURN → 聚合 false；returnToStylingPlan=true → completionCondition 提前结束多实例。</p>
 *
 * <p>监听器扩展属性约定见夹具注释：platformCollection（集合变量名）、branchType（缺省 MAIN）。
 * 多实例办理人由 candidate-invoker mock 的有序集合展开，与平台目标 assignee 保持一致。</p>
 */
@Sql(scripts = "/sql/create_tables.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
@Sql(scripts = "/sql/clean.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
public class LaunchPlatformLaunchFlowableTest extends BaseFlymooFlowableUnitTest {

    private static final LocalDateTime TAOBAO_DEADLINE = LocalDateTime.of(2026, 12, 1, 0, 0);
    private static final LocalDateTime JD_DEADLINE = LocalDateTime.of(2026, 12, 2, 0, 0);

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
    private LaunchPlatformReviewMapper platformReviewMapper;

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

    private Long createProcess(String businessKey) {
        LaunchProcessCreateReqDTO req = new LaunchProcessCreateReqDTO();
        req.setBusinessKey(businessKey);
        req.setDevelopYear("2026");
        req.setSeason("夏");
        req.setMainPlatform("TAOBAO");
        req.setKeyStyle(false);
        req.setSampleDeliveryStartTime(LocalDateTime.of(2026, 11, 20, 10, 0));
        req.setAssignees(Map.of());
        req.setStylingPlanReviewerIds(List.of(3L));
        req.setPageReviewerIds(List.of(5L));
        req.setLaunchTargets(List.of(
                buildTarget("TAOBAO", 6L, TAOBAO_DEADLINE), buildTarget("JD", 7L, JD_DEADLINE)));
        req.setNeedStillImageColorCorrection(true);
        req.setNeedVideoScriptProduction(false);
        return processService.create(1L, req);
    }

    private LaunchTargetDTO buildTarget(String platformCode, Long assignee, LocalDateTime deadline) {
        LaunchTargetDTO target = new LaunchTargetDTO();
        target.setPlatformCode(platformCode);
        target.setAssignee(assignee);
        target.setDeadline(deadline);
        return target;
    }

    private String procInstId(Long processId) {
        LaunchProcessDO process = processMapper.selectById(processId);
        return process.getProcessInstanceId();
    }

    private List<Task> activeTasks(String procInstId) {
        return flowableTaskService.createTaskQuery().processInstanceId(procInstId).list();
    }

    private Task taskByNode(String procInstId, String nodeCode) {
        return activeTasks(procInstId).stream()
                .filter(t -> nodeCode.equals(t.getFormKey())).findFirst().orElseThrow();
    }

    private Task launchTask(String procInstId, String assignee) {
        return activeTasks(procInstId).stream()
                .filter(t -> NodeCodeConstants.PRODUCT_LAUNCH.equals(t.getFormKey())
                        && assignee.equals(t.getAssignee())).findFirst().orElseThrow();
    }

    private CompleteTaskReqDTO completeReq(String taskId, String decision) {
        CompleteTaskReqDTO req = new CompleteTaskReqDTO();
        req.setTaskId(taskId);
        req.setDecision(decision);
        req.setComment("意见");
        return req;
    }

    private CompleteTaskReqDTO platformReq(String taskId, String platformCode, String decision,
                                           boolean returnToStylingPlan) {
        CompleteTaskReqDTO req = completeReq(taskId, decision);
        PlatformDecisionDTO pd = new PlatformDecisionDTO();
        pd.setPlatformCode(platformCode);
        pd.setDecision(decision);
        pd.setReturnToStylingPlan(returnToStylingPlan);
        req.setPlatformDecision(pd);
        return req;
    }

    private void approveVideo(String procInstId) {
        Task video = taskByNode(procInstId, NodeCodeConstants.VIDEO_REVIEW);
        taskService.completeTask(operatorId(video), completeReq(video.getId(), NodeDecisionConstants.APPROVE));
    }

    private Long operatorId(Task task) {
        String assignee = task.getAssignee();
        return assignee == null || assignee.isBlank() ? 1L : Long.valueOf(assignee);
    }

    private LaunchPlatformReviewDO reviewRow(Long processId, String branch, String platformCode) {
        return platformReviewMapper.selectByUnique(processId, branch, platformCode);
    }

    private void setManualTargets(String procInstId) {
        List<Map<String, Object>> targets = new ArrayList<>();
        targets.add(targetMap("DOUYIN", 8L, TAOBAO_DEADLINE));
        targets.add(targetMap("PDD", 9L, JD_DEADLINE));
        runtimeService.setVariable(procInstId, "manualLaunchTargets", targets);
    }

    private Map<String, Object> targetMap(String platformCode, Long assignee, LocalDateTime deadline) {
        Map<String, Object> item = new HashMap<>();
        item.put("platformCode", platformCode);
        item.put("assignee", assignee);
        item.put("deadline", deadline);
        return item;
    }

    // ========== 场景 a：启动后按 target 预建行，branch_type 隔离 ==========

    @Test
    public void testPrebuild_mainBranch_rowsMatchTargets() {
        deploy("bpmn/flymoo-test-product-launch.bpmn20.xml");
        stubReviewers(6L, 7L);
        Long processId = createProcess("BK-PL-PRE-001");
        String procInstId = procInstId(processId);

        List<LaunchPlatformReviewDO> rows = platformReviewMapper.selectByProcessAndBranch(
                processId, BranchTypeEnum.MAIN.getType());
        assertEquals(2, rows.size());
        LaunchPlatformReviewDO taobao = reviewRow(processId, BranchTypeEnum.MAIN.getType(), "TAOBAO");
        assertEquals(6L, taobao.getAssigneeId());
        assertEquals(TAOBAO_DEADLINE, taobao.getDeadline());
        assertEquals("", taobao.getDecision());
        assertNull(taobao.getReviewTime());
        LaunchPlatformReviewDO jd = reviewRow(processId, BranchTypeEnum.MAIN.getType(), "JD");
        assertEquals(7L, jd.getAssigneeId());
        assertEquals(JD_DEADLINE, jd.getDeadline());
        // MI 实例数与目标数一致
        assertEquals(2, activeTasks(procInstId).stream()
                .filter(t -> NodeCodeConstants.PRODUCT_LAUNCH.equals(t.getFormKey())).count());
        assertTrue(platformReviewMapper.selectByProcessAndBranch(
                processId, BranchTypeEnum.MANUAL_PAGE_BRANCH.getType()).isEmpty());
    }

    @Test
    public void testPrebuild_manualBranch_isolatedFromMain() {
        deploy("bpmn/flymoo-test-manual-product-launch.bpmn20.xml");
        stubReviewers(8L, 9L);
        Long processId = createProcess("BK-PL-PRE-002");
        String procInstId = procInstId(processId);
        setManualTargets(procInstId);

        Task assign = taskByNode(procInstId, NodeCodeConstants.MANUAL_PAGE_LAUNCH_ASSIGN);
        taskService.completeTask(operatorId(assign), completeReq(assign.getId(), NodeDecisionConstants.APPROVE));

        List<LaunchPlatformReviewDO> manualRows = platformReviewMapper.selectByProcessAndBranch(
                processId, BranchTypeEnum.MANUAL_PAGE_BRANCH.getType());
        assertEquals(2, manualRows.size());
        assertEquals(8L, reviewRow(processId, BranchTypeEnum.MANUAL_PAGE_BRANCH.getType(), "DOUYIN").getAssigneeId());
        assertEquals("", reviewRow(processId, BranchTypeEnum.MANUAL_PAGE_BRANCH.getType(), "PDD").getDecision());
        // 支线预建不污染主线
        assertTrue(platformReviewMapper.selectByProcessAndBranch(
                processId, BranchTypeEnum.MAIN.getType()).isEmpty());

        Task manualLaunch = activeTasks(procInstId).stream()
                .filter(t -> NodeCodeConstants.MANUAL_PRODUCT_LAUNCH.equals(t.getFormKey()))
                .findFirst().orElseThrow();
        LaunchTaskDetailRespDTO detail = taskService.getTaskDetail(8L, manualLaunch.getId());
        assertEquals(BranchTypeEnum.MANUAL_PAGE_BRANCH.getType(), detail.getBranchType());
        assertTrue(detail.getFrozen());
        assertEquals(2, detail.getPlatforms().size());
    }

    // ========== 场景 b：末平台全 APPROVE 写聚合 ==========

    @Test
    public void testLastPlatform_allApprove_writesAggregate() {
        deploy("bpmn/flymoo-test-product-launch.bpmn20.xml");
        stubReviewers(6L, 7L);
        Long processId = createProcess("BK-PL-AGG-001");
        String procInstId = procInstId(processId);
        approveVideo(procInstId);

        Task t6 = launchTask(procInstId, "6");
        taskService.completeTask(6L, platformReq(t6.getId(), "TAOBAO", NodeDecisionConstants.APPROVE, false));
        assertNull(runtimeService.getVariable(procInstId, "productLaunchAllApproved"));

        Task t7 = launchTask(procInstId, "7");
        taskService.completeTask(7L, platformReq(t7.getId(), "JD", NodeDecisionConstants.APPROVE, false));
        assertEquals(true, runtimeService.getVariable(procInstId, "productLaunchAllApproved"));
        assertEquals(NodeDecisionConstants.APPROVE, reviewRow(processId, BranchTypeEnum.MAIN.getType(), "TAOBAO").getDecision());
        assertNotNull(reviewRow(processId, BranchTypeEnum.MAIN.getType(), "JD").getReviewTime());
        assertEquals(NodeCodeConstants.COPY_OUTPUT, taskByNode(procInstId, NodeCodeConstants.COPY_OUTPUT).getFormKey());
    }

    @Test
    public void testManualBranch_lastPlatformWritesManualAggregate() {
        deploy("bpmn/flymoo-test-manual-product-launch.bpmn20.xml");
        stubReviewers(8L, 9L);
        Long processId = createProcess("BK-PL-AGG-002");
        String procInstId = procInstId(processId);
        setManualTargets(procInstId);
        Task assign = taskByNode(procInstId, NodeCodeConstants.MANUAL_PAGE_LAUNCH_ASSIGN);
        taskService.completeTask(operatorId(assign), completeReq(assign.getId(), NodeDecisionConstants.APPROVE));

        // 支线同样受视频冻结约束
        Task m8 = activeTasks(procInstId).stream()
                .filter(t -> NodeCodeConstants.MANUAL_PRODUCT_LAUNCH.equals(t.getFormKey())
                        && "8".equals(t.getAssignee())).findFirst().orElseThrow();
        assertServiceException(() -> taskService.completeTask(8L,
                platformReq(m8.getId(), "DOUYIN", NodeDecisionConstants.APPROVE, false)), TASK_FROZEN);
        runtimeService.setVariable(procInstId, "videoReviewApproved", true);

        taskService.completeTask(8L, platformReq(m8.getId(), "DOUYIN", NodeDecisionConstants.APPROVE, false));
        assertNull(runtimeService.getVariable(procInstId, "manualProductLaunchAllApproved"));
        Task m9 = activeTasks(procInstId).stream()
                .filter(t -> NodeCodeConstants.MANUAL_PRODUCT_LAUNCH.equals(t.getFormKey())
                        && "9".equals(t.getAssignee())).findFirst().orElseThrow();
        taskService.completeTask(9L, platformReq(m9.getId(), "PDD", NodeDecisionConstants.APPROVE, false));
        assertEquals(true, runtimeService.getVariable(procInstId, "manualProductLaunchAllApproved"));
        // 主线聚合变量不受支线影响
        assertNull(runtimeService.getVariable(procInstId, "productLaunchAllApproved"));
    }

    // ========== 场景 c：冻结拒绝 APPROVE，视频通过后同一任务解锁 ==========

    @Test
    public void testFrozen_approveRejected_videoApproveUnlocksSameTask() {
        deploy("bpmn/flymoo-test-product-launch.bpmn20.xml");
        stubReviewers(6L, 7L);
        Long processId = createProcess("BK-PL-FRZ-001");
        String procInstId = procInstId(processId);

        Task t6 = launchTask(procInstId, "6");
        LaunchTaskDetailRespDTO frozenDetail = taskService.getTaskDetail(6L, t6.getId());
        assertTrue(frozenDetail.getFrozen());
        assertEquals("RETURN_TO_ACTIVE_VIDEO_TASK", frozenDetail.getWaitingAction());
        assertEquals(BranchTypeEnum.MAIN.getType(), frozenDetail.getBranchType());
        assertEquals(2, frozenDetail.getPlatforms().size());

        assertServiceException(() -> taskService.completeTask(6L,
                platformReq(t6.getId(), "TAOBAO", NodeDecisionConstants.APPROVE, false)), TASK_FROZEN);
        // 拒绝后任务与预建行原样保留
        assertNotNull(flowableTaskService.createTaskQuery().taskId(t6.getId()).singleResult());
        assertEquals("", reviewRow(processId, BranchTypeEnum.MAIN.getType(), "TAOBAO").getDecision());
        Long rowId = reviewRow(processId, BranchTypeEnum.MAIN.getType(), "TAOBAO").getId();

        approveVideo(procInstId);
        assertEquals(true, runtimeService.getVariable(procInstId, "videoReviewApproved"));
        // 解锁实时生效：同一任务可 APPROVE，无需重建
        assertFalse(taskService.getTaskDetail(6L, t6.getId()).getFrozen());
        taskService.completeTask(6L, platformReq(t6.getId(), "TAOBAO", NodeDecisionConstants.APPROVE, false));
        LaunchPlatformReviewDO row = reviewRow(processId, BranchTypeEnum.MAIN.getType(), "TAOBAO");
        assertEquals(rowId, row.getId());
        assertEquals(NodeDecisionConstants.APPROVE, row.getDecision());
        assertEquals(2, platformReviewMapper.selectByProcessAndBranch(
                processId, BranchTypeEnum.MAIN.getType()).size());
    }

    @Test
    public void testFrozen_returnAllowed() {
        deploy("bpmn/flymoo-test-product-launch.bpmn20.xml");
        stubReviewers(6L, 7L);
        Long processId = createProcess("BK-PL-FRZ-002");
        String procInstId = procInstId(processId);

        Task t6 = launchTask(procInstId, "6");
        taskService.completeTask(6L, platformReq(t6.getId(), "TAOBAO", NodeDecisionConstants.RETURN, false));
        assertEquals(NodeDecisionConstants.RETURN,
                reviewRow(processId, BranchTypeEnum.MAIN.getType(), "TAOBAO").getDecision());
        assertNull(runtimeService.getVariable(procInstId, "videoReviewApproved"));
    }

    @Test
    public void testTaskDetail_nonLaunchNodeNotFrozen() {
        deploy("bpmn/flymoo-test-product-launch.bpmn20.xml");
        stubReviewers(6L, 7L);
        Long processId = createProcess("BK-PL-FRZ-003");
        String procInstId = procInstId(processId);

        Task video = taskByNode(procInstId, NodeCodeConstants.VIDEO_REVIEW);
        LaunchTaskDetailRespDTO detail = taskService.getTaskDetail(operatorId(video), video.getId());
        assertFalse(detail.getFrozen());
        assertNull(detail.getWaitingAction());
        assertNull(detail.getPlatforms());
        assertEquals(BranchTypeEnum.MAIN.getType(), detail.getBranchType());
    }

    // ========== 场景 d：任平台 RETURN → 聚合 false；整改重做不重建行 ==========

    @Test
    public void testAnyReturn_aggregateFalse_reworkKeepsRows() {
        deploy("bpmn/flymoo-test-product-launch.bpmn20.xml");
        stubReviewers(6L, 7L);
        Long processId = createProcess("BK-PL-RET-001");
        String procInstId = procInstId(processId);
        approveVideo(procInstId);

        Task t6 = launchTask(procInstId, "6");
        taskService.completeTask(6L, platformReq(t6.getId(), "TAOBAO", NodeDecisionConstants.RETURN, false));
        assertNull(runtimeService.getVariable(procInstId, "productLaunchAllApproved"));
        Task t7 = launchTask(procInstId, "7");
        taskService.completeTask(7L, platformReq(t7.getId(), "JD", NodeDecisionConstants.APPROVE, false));
        assertEquals(false, runtimeService.getVariable(procInstId, "productLaunchAllApproved"));
        Task rework = taskByNode(procInstId, NodeCodeConstants.PAGE_LAUNCH_ASSIGN);

        // 整改重做：MI 重建任务但平台行保留，upsert 覆盖旧决定
        taskService.completeTask(operatorId(rework), completeReq(rework.getId(), NodeDecisionConstants.APPROVE));
        assertEquals(2, activeTasks(procInstId).stream()
                .filter(t -> NodeCodeConstants.PRODUCT_LAUNCH.equals(t.getFormKey())).count());
        assertEquals(NodeDecisionConstants.RETURN,
                reviewRow(processId, BranchTypeEnum.MAIN.getType(), "TAOBAO").getDecision());
        Task r6 = launchTask(procInstId, "6");
        taskService.completeTask(6L, platformReq(r6.getId(), "TAOBAO", NodeDecisionConstants.APPROVE, false));
        Task r7 = launchTask(procInstId, "7");
        taskService.completeTask(7L, platformReq(r7.getId(), "JD", NodeDecisionConstants.APPROVE, false));
        assertEquals(true, runtimeService.getVariable(procInstId, "productLaunchAllApproved"));
        assertEquals(2, platformReviewMapper.selectByProcessAndBranch(
                processId, BranchTypeEnum.MAIN.getType()).size());
    }

    // ========== 场景 e：returnToStylingPlan=true 提前结束多实例 ==========

    @Test
    public void testReturnToStylingPlan_earlyEndsMultiInstance() {
        deploy("bpmn/flymoo-test-product-launch.bpmn20.xml");
        stubReviewers(6L, 7L);
        Long processId = createProcess("BK-PL-RTS-001");
        String procInstId = procInstId(processId);

        Task t6 = launchTask(procInstId, "6");
        Task t7 = launchTask(procInstId, "7");
        // 冻结期 RETURN 类操作允许；returnToStylingPlan 触发 completionCondition 提前结束
        taskService.completeTask(6L, platformReq(t6.getId(), "TAOBAO", NodeDecisionConstants.RETURN, true));

        assertEquals(true, runtimeService.getVariable(procInstId, "productLaunchReturnToStylingPlan"));
        assertNull(flowableTaskService.createTaskQuery().taskId(t7.getId()).singleResult());
        assertTrue(activeTasks(procInstId).stream()
                .noneMatch(t -> NodeCodeConstants.PRODUCT_LAUNCH.equals(t.getFormKey())));
        assertEquals(NodeCodeConstants.STYLING_PLAN_OUTPUT,
                taskByNode(procInstId, NodeCodeConstants.STYLING_PLAN_OUTPUT).getFormKey());
    }

}