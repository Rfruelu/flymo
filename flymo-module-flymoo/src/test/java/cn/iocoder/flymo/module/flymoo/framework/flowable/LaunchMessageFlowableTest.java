package cn.iocoder.flymo.module.flymoo.framework.flowable;

import cn.iocoder.flymo.framework.common.exception.ServiceException;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenParamsDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.LaunchProcessCreateReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.LaunchTargetDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.TriggerManualBranchReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.TriggerReshootReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.CompleteTaskReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.LaunchTaskDetailRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.PlatformDecisionDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationTaskDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.process.LaunchProcessDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchPlatformReviewDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationTaskMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.process.LaunchProcessMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchPlatformReviewMapper;
import cn.iocoder.flymo.module.flymoo.enums.AiGenTypeEnum;
import cn.iocoder.flymo.module.flymoo.enums.AiGenerationStatusEnum;
import cn.iocoder.flymo.module.flymoo.enums.BranchTypeEnum;
import cn.iocoder.flymo.module.flymoo.enums.LaunchProcessStatusEnum;
import cn.iocoder.flymo.module.flymoo.enums.NodeCodeConstants;
import cn.iocoder.flymo.module.flymoo.enums.NodeDecisionConstants;
import cn.iocoder.flymo.module.flymoo.service.process.LaunchMessageServiceImpl;
import cn.iocoder.flymo.module.flymoo.service.process.LaunchProcessServiceImpl;
import cn.iocoder.flymo.module.flymoo.service.task.LaunchTaskServiceImpl;
import jakarta.annotation.Resource;
import org.flowable.engine.HistoryService;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.task.api.Task;
import org.flowable.engine.history.HistoricProcessInstance;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.redisson.api.RLock;
import org.springframework.test.context.jdbc.Sql;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;

import static cn.iocoder.flymo.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.LAUNCH_PROCESS_ASSIGNEE_KEY_INVALID;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.LAUNCH_PROCESS_NOT_EXISTS;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.MANUAL_BRANCH_ALREADY_STARTED;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.MANUAL_BRANCH_NODE_NOT_ALLOWED;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.RESHOOT_NODE_INVALID;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.TRIGGER_TASK_PROCESS_MISMATCH;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

/**
 * 015 消息触发集成测试：真实 Flowable 引擎 + H2 + 消息夹具（非中断事件子流程 / 中断型边界消息）。
 *
 * <p>覆盖验收：①支线只启动一次（重复触发 MANUAL_BRANCH_ALREADY_STARTED、非允许节点
 * MANUAL_BRANCH_NODE_NOT_ALLOWED、并发仅一个成功）；②补拍取消当前 AI 图片任务（CANCELED）并进补拍节点，
 * 非白名单 RESHOOT_NODE_INVALID，补拍完成按 stillPhotoReshootReturnNode 直接重建触发的生成节点；
 * ③终止写三要素 + status=TERMINATED 且 B3 事件子流程正常结束，二次终止幂等。</p>
 *
 * <p>支线配置变量（manualPageAssignees 展平 / manualPageReviewerIds / manualLaunchTargets）必须在发消息前
 * 写流程实例全局作用域：本测试用支线会签读模型与平台审核预建行两条真实读路径证明其可见性。</p>
 */
@Sql(scripts = "/sql/create_tables.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
@Sql(scripts = "/sql/clean.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
public class LaunchMessageFlowableTest extends BaseFlymooFlowableUnitTest {

    private static final String BRANCH_FIXTURE = "bpmn/flymoo-test-message-branch.bpmn20.xml";
    private static final String RESHOOT_FIXTURE = "bpmn/flymoo-test-message-reshoot.bpmn20.xml";
    private static final LocalDateTime DEADLINE = LocalDateTime.of(2026, 12, 1, 0, 0);

    @Resource
    private RepositoryService repositoryService;
    @Resource
    private RuntimeService runtimeService;
    @Resource
    private HistoryService historyService;
    @Resource
    private TaskService flowableTaskService;

    @Resource
    private LaunchProcessServiceImpl processService;
    @Resource
    private LaunchTaskServiceImpl launchTaskService;
    @Resource
    private LaunchMessageServiceImpl messageService;

    @Resource
    private LaunchProcessMapper processMapper;
    @Resource
    private AiGenerationTaskMapper aiTaskMapper;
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

    private void stubCandidates(Long... ids) {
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
        req.setLaunchTargets(List.of(buildTarget("TAOBAO", 6L)));
        req.setNeedStillImageColorCorrection(false);
        req.setNeedVideoScriptProduction(false);
        return processService.create(1L, req);
    }

    private LaunchTargetDTO buildTarget(String platformCode, Long assignee) {
        LaunchTargetDTO target = new LaunchTargetDTO();
        target.setPlatformCode(platformCode);
        target.setAssignee(assignee);
        target.setDeadline(DEADLINE);
        return target;
    }

    private String procInstId(Long processId) {
        return processMapper.selectById(processId).getProcessInstanceId();
    }

    private List<Task> activeTasks(String procInstId) {
        return flowableTaskService.createTaskQuery().processInstanceId(procInstId).list();
    }

    private Task taskByNode(String procInstId, String nodeCode) {
        return activeTasks(procInstId).stream()
                .filter(t -> nodeCode.equals(t.getFormKey())).findFirst().orElseThrow();
    }

    private Task onlyTask(String procInstId) {
        List<Task> tasks = activeTasks(procInstId);
        assertEquals(1, tasks.size(), "期望流程只停在一个节点，实际：" + tasks.stream()
                .map(Task::getTaskDefinitionKey).toList());
        return tasks.get(0);
    }

    private CompleteTaskReqDTO completeReq(String taskId, String decision) {
        CompleteTaskReqDTO req = new CompleteTaskReqDTO();
        req.setTaskId(taskId);
        req.setDecision(decision);
        req.setComment("意见");
        return req;
    }

    private void approve(String procInstId, String nodeCode) {
        Task task = taskByNode(procInstId, nodeCode);
        String assignee = task.getAssignee();
        Long operatorId = assignee == null || assignee.isBlank() ? 1L : Long.valueOf(assignee);
        launchTaskService.completeTask(operatorId, completeReq(task.getId(), NodeDecisionConstants.APPROVE));
    }

    private TriggerManualBranchReqDTO branchReq(Long processId, String taskId) {
        TriggerManualBranchReqDTO req = new TriggerManualBranchReqDTO();
        req.setId(processId);
        req.setTaskId(taskId);
        req.setManualPageAssignees(Map.of(
                "manualPageProductionAssignAssignee", "8",
                "manualPageProductionAssignee", "8",
                "manualPageLaunchAssignAssignee", "8"));
        req.setManualPageReviewerIds(List.of(5L));
        req.setManualLaunchTargets(List.of(buildTarget("DOUYIN", 8L), buildTarget("PDD", 9L)));
        return req;
    }

    private TriggerReshootReqDTO reshootReq(Long processId, String taskId) {
        TriggerReshootReqDTO req = new TriggerReshootReqDTO();
        req.setId(processId);
        req.setTaskId(taskId);
        req.setReshootAssignee("9");
        return req;
    }

    private AiGenerationTaskDO insertAiTask(Long processId, String nodeCode, Integer status, String requestId) {
        AiGenParamsDTO params = new AiGenParamsDTO();
        params.setSizeTier("1K");
        params.setRatio("3:4");
        params.setCount(1);
        AiGenerationTaskDO task = AiGenerationTaskDO.builder()
                .processId(processId).nodeCode(nodeCode).styleId(0L)
                .genType(AiGenTypeEnum.IMAGE.getType()).modelId(66L)
                .params(params).promptId(0L).promptSnapshot("snapshot")
                .requestId(requestId).externalTaskId("").status(status)
                .errorMsg("").retryCount(0).nextPollTime(LocalDateTime.now()).build();
        aiTaskMapper.insert(task);
        return task;
    }

    private Integer aiStatus(Long id) {
        return aiTaskMapper.selectById(id).getStatus();
    }

    private boolean branchStarted(String procInstId) {
        return Boolean.TRUE.equals(runtimeService.getVariable(procInstId, "manualPageBranchStarted"));
    }

    /** 部署支线夹具并推进到允许节点 COPY_OUTPUT */
    private Long atCopyOutput(String businessKey) {
        deploy(BRANCH_FIXTURE);
        Long processId = createProcess(businessKey);
        String procInstId = procInstId(processId);
        assertEquals(NodeCodeConstants.SAMPLE_DELIVERY, onlyTask(procInstId).getFormKey());
        approve(procInstId, NodeCodeConstants.SAMPLE_DELIVERY);
        assertEquals(NodeCodeConstants.COPY_OUTPUT, onlyTask(procInstId).getFormKey());
        return processId;
    }

    // ========== 验收 1：支线只启动一次 + 允许节点校验 ==========

    @Test
    public void testManualBranch_triggerOnce_startsSubprocessWithoutInterruptingMain() {
        Long processId = atCopyOutput("BK-MSG-BR-001");
        String procInstId = procInstId(processId);
        Task main = onlyTask(procInstId);
        assertFalse(branchStarted(procInstId));

        messageService.startManualPageBranch(1L, branchReq(processId, main.getId()));

        assertTrue(branchStarted(procInstId));
        // 非中断：主线任务原样保留，支线任务另起一条执行路径
        assertNotNull(flowableTaskService.createTaskQuery().taskId(main.getId()).singleResult());
        Task branchTask = taskByNode(procInstId, NodeCodeConstants.MANUAL_PAGE_PRODUCTION_ASSIGN);
        assertEquals("manualPageProductionAssign", branchTask.getTaskDefinitionKey());
        assertEquals(2, activeTasks(procInstId).size());
        assertNotNull(runtimeService.createProcessInstanceQuery().processInstanceId(procInstId).singleResult());
    }

    @Test
    public void testManualBranch_triggerTwice_alreadyStartedAndStateUnchanged() {
        Long processId = atCopyOutput("BK-MSG-BR-002");
        String procInstId = procInstId(processId);
        Task main = onlyTask(procInstId);
        messageService.startManualPageBranch(1L, branchReq(processId, main.getId()));
        List<String> before = activeTasks(procInstId).stream().map(Task::getId).sorted().toList();

        assertServiceException(() -> messageService.startManualPageBranch(1L,
                branchReq(processId, main.getId())), MANUAL_BRANCH_ALREADY_STARTED);

        assertEquals(before, activeTasks(procInstId).stream().map(Task::getId).sorted().toList());
        assertTrue(branchStarted(procInstId));
        assertEquals(1, activeTasks(procInstId).stream()
                .filter(t -> NodeCodeConstants.MANUAL_PAGE_PRODUCTION_ASSIGN.equals(t.getFormKey())).count());
    }

    @Test
    public void testManualBranch_nodeNotAllowed_rejectedWithoutSideEffect() {
        deploy(BRANCH_FIXTURE);
        Long processId = createProcess("BK-MSG-BR-003");
        String procInstId = procInstId(processId);
        Task sampleDelivery = onlyTask(procInstId);
        assertEquals(NodeCodeConstants.SAMPLE_DELIVERY, sampleDelivery.getFormKey());

        assertServiceException(() -> messageService.startManualPageBranch(1L,
                branchReq(processId, sampleDelivery.getId())), MANUAL_BRANCH_NODE_NOT_ALLOWED);

        assertFalse(branchStarted(procInstId));
        assertEquals(List.of(sampleDelivery.getId()), activeTasks(procInstId).stream().map(Task::getId).toList());
    }

    @Test
    public void testManualBranch_unknownTask_rejectedAsNodeNotAllowed() {
        Long processId = atCopyOutput("BK-MSG-BR-004");
        String procInstId = procInstId(processId);

        assertServiceException(() -> messageService.startManualPageBranch(1L,
                branchReq(processId, "task-not-exists")), MANUAL_BRANCH_NODE_NOT_ALLOWED);

        assertFalse(branchStarted(procInstId));
        assertEquals(NodeCodeConstants.COPY_OUTPUT, onlyTask(procInstId).getFormKey());
    }

    @Test
    public void testManualBranch_allowedAtStylingPlanOutput() {
        Long processId = atCopyOutput("BK-MSG-BR-005");
        String procInstId = procInstId(processId);
        approve(procInstId, NodeCodeConstants.COPY_OUTPUT);
        Task stylingOutput = onlyTask(procInstId);
        assertEquals(NodeCodeConstants.STYLING_PLAN_OUTPUT, stylingOutput.getFormKey());

        messageService.startManualPageBranch(1L, branchReq(processId, stylingOutput.getId()));

        assertTrue(branchStarted(procInstId));
        assertNotNull(taskByNode(procInstId, NodeCodeConstants.MANUAL_PAGE_PRODUCTION_ASSIGN));
    }

    @Test
    public void testManualBranch_taskFromAnotherProcess_rejectedWithoutSideEffect() {
        deploy(BRANCH_FIXTURE);
        Long processA = createProcess("BK-MSG-BR-XPROC-A");
        Long processB = createProcess("BK-MSG-BR-XPROC-B");
        approve(procInstId(processA), NodeCodeConstants.SAMPLE_DELIVERY);
        approve(procInstId(processB), NodeCodeConstants.SAMPLE_DELIVERY);
        Task taskOfB = onlyTask(procInstId(processB));

        assertServiceException(() -> messageService.startManualPageBranch(1L,
                branchReq(processA, taskOfB.getId())), TRIGGER_TASK_PROCESS_MISMATCH);

        assertFalse(branchStarted(procInstId(processA)));
        assertEquals(NodeCodeConstants.COPY_OUTPUT, onlyTask(procInstId(processA)).getFormKey());
        assertEquals(NodeCodeConstants.COPY_OUTPUT, onlyTask(procInstId(processB)).getFormKey());
    }

    @Test
    public void testManualBranch_reservedAssigneeKey_rejectedWithoutSideEffect() {
        Long processId = atCopyOutput("BK-MSG-BR-INVALID-KEY");
        String procInstId = procInstId(processId);
        Task main = onlyTask(procInstId);
        TriggerManualBranchReqDTO req = branchReq(processId, main.getId());
        req.setManualPageAssignees(Map.of("flymooProcessId", "999"));

        assertServiceException(() -> messageService.startManualPageBranch(1L, req),
                LAUNCH_PROCESS_ASSIGNEE_KEY_INVALID, "flymooProcessId");

        assertFalse(branchStarted(procInstId));
        assertEquals(List.of(main.getId()), activeTasks(procInstId).stream().map(Task::getId).toList());
    }

    @Test
    public void testManualBranch_processNotExists() {
        assertServiceException(() -> messageService.startManualPageBranch(1L,
                branchReq(999L, "task-1")), LAUNCH_PROCESS_NOT_EXISTS);
    }

    // ========== 验收 1 附带：支线配置变量写全局作用域，支线真实读路径可见 ==========

    @Test
    @SuppressWarnings("unchecked")
    public void testManualBranch_configVarsGlobalAndReadableByBranchChain() {
        Long processId = atCopyOutput("BK-MSG-BR-006");
        String procInstId = procInstId(processId);
        Task main = onlyTask(procInstId);

        messageService.startManualPageBranch(1L, branchReq(processId, main.getId()));

        // manualPageAssignees 展平为全局变量（与 002 启动时 assignees 一致）
        assertEquals("8", runtimeService.getVariable(procInstId, "manualPageProductionAssignee"));
        assertEquals(List.of(5L), runtimeService.getVariable(procInstId, "manualPageReviewerIds"));
        // LaunchTargetDTO 未实现 Serializable，必须转 List<Map>（与 002/013 launchTargets 一致）
        Object targets = runtimeService.getVariable(procInstId, "manualLaunchTargets");
        assertTrue(targets instanceof List);
        Map<String, Object> first = (Map<String, Object>) ((List<?>) targets).get(0);
        assertEquals("DOUYIN", first.get("platformCode"));
        assertEquals(8L, first.get("assignee"));
        assertEquals(DEADLINE, first.get("deadline"));
        assertEquals(List.of(8L, 9L), runtimeService.getVariable(procInstId, "manualProductLaunchAssigneeIds"));

        // 读路径一：支线会签读模型读到 manualPageReviewerIds
        stubCandidates(8L);
        approve(procInstId, NodeCodeConstants.MANUAL_PAGE_PRODUCTION_ASSIGN);
        stubCandidates(5L);
        approve(procInstId, NodeCodeConstants.MANUAL_PAGE_PRODUCTION);
        Task review = taskByNode(procInstId, NodeCodeConstants.MANUAL_PAGE_REVIEW);
        LaunchTaskDetailRespDTO reviewDetail = launchTaskService.getTaskDetail(5L, review.getId());
        assertEquals(List.of(5L), reviewDetail.getCountersign().getReviewerIds());
        assertEquals(1, reviewDetail.getCountersign().getTotal());

        // 读路径二：支线上新 TASK_CREATED 按 manualLaunchTargets 预建平台审核行
        launchTaskService.completeTask(5L, completeReq(review.getId(), NodeDecisionConstants.APPROVE));
        stubCandidates(8L, 9L);
        approve(procInstId, NodeCodeConstants.MANUAL_PAGE_LAUNCH_ASSIGN);
        List<LaunchPlatformReviewDO> rows = platformReviewMapper.selectByProcessAndBranch(
                processId, BranchTypeEnum.MANUAL_PAGE_BRANCH.getType());
        assertEquals(2, rows.size());
        assertEquals(8L, platformReviewMapper.selectByUnique(processId,
                BranchTypeEnum.MANUAL_PAGE_BRANCH.getType(), "DOUYIN").getAssigneeId());
        assertEquals(9L, platformReviewMapper.selectByUnique(processId,
                BranchTypeEnum.MANUAL_PAGE_BRANCH.getType(), "PDD").getAssigneeId());
        // 支线预建不污染主线分支：主线仍停在 COPY_OUTPUT，尚未到上新节点，MAIN 分支应为 0 行
        assertEquals(0, platformReviewMapper.selectByProcessAndBranch(
                processId, BranchTypeEnum.MAIN.getType()).size());
        // 主线仍停在触发时的节点
        assertNotNull(flowableTaskService.createTaskQuery().taskId(main.getId()).singleResult());
    }

    @Test
    public void testManualBranch_branchCompletesWithoutEndingMainLine() {
        Long processId = atCopyOutput("BK-MSG-BR-007");
        String procInstId = procInstId(processId);
        Task main = onlyTask(procInstId);
        messageService.startManualPageBranch(1L, branchReq(processId, main.getId()));

        stubCandidates(8L);
        approve(procInstId, NodeCodeConstants.MANUAL_PAGE_PRODUCTION_ASSIGN);
        stubCandidates(5L);
        approve(procInstId, NodeCodeConstants.MANUAL_PAGE_PRODUCTION);
        Task review = taskByNode(procInstId, NodeCodeConstants.MANUAL_PAGE_REVIEW);
        launchTaskService.completeTask(5L, completeReq(review.getId(), NodeDecisionConstants.APPROVE));
        stubCandidates(8L, 9L);
        approve(procInstId, NodeCodeConstants.MANUAL_PAGE_LAUNCH_ASSIGN);
        runtimeService.setVariable(procInstId, "videoReviewApproved", true);
        for (String assignee : List.of("8", "9")) {
            Task launch = activeTasks(procInstId).stream()
                    .filter(t -> NodeCodeConstants.MANUAL_PRODUCT_LAUNCH.equals(t.getFormKey())
                            && assignee.equals(t.getAssignee())).findFirst().orElseThrow();
            CompleteTaskReqDTO req = completeReq(launch.getId(), NodeDecisionConstants.APPROVE);
            PlatformDecisionDTO decision = new PlatformDecisionDTO();
            decision.setPlatformCode("8".equals(assignee) ? "DOUYIN" : "PDD");
            decision.setDecision(NodeDecisionConstants.APPROVE);
            decision.setReturnToStylingPlan(false);
            req.setPlatformDecision(decision);
            launchTaskService.completeTask(Long.valueOf(assignee), req);
        }

        // 支线结束不影响主线：主线任务仍在，实例未结束
        assertTrue(activeTasks(procInstId).stream()
                .noneMatch(t -> NodeCodeConstants.MANUAL_PRODUCT_LAUNCH.equals(t.getFormKey())));
        assertEquals(List.of(main.getId()), activeTasks(procInstId).stream().map(Task::getId).toList());
        assertNotNull(runtimeService.createProcessInstanceQuery().processInstanceId(procInstId).singleResult());
        assertEquals(LaunchProcessStatusEnum.RUNNING.getStatus(), processMapper.selectById(processId).getStatus());
    }

    // ========== 验收 4：并发触发同一操作只有一个成功（Redisson 锁） ==========

    @Test
    public void testManualBranch_concurrent_onlyOneSucceeds() throws Exception {
        Long processId = atCopyOutput("BK-MSG-BR-008");
        String procInstId = procInstId(processId);
        Task main = onlyTask(procInstId);
        TriggerManualBranchReqDTO req = branchReq(processId, main.getId());

        String lockKey = "flymoo:branch:trigger:" + processId;
        RLock rLock = redissonClient.getLock(lockKey);
        ReentrantLock real = REAL_LOCKS.get(lockKey);
        CountDownLatch acquired = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicBoolean firstHolder = new AtomicBoolean(true);
        doAnswer(invocation -> {
            boolean ok = real.tryLock();
            if (ok && firstHolder.compareAndSet(true, false)) {
                acquired.countDown();
                assertTrue(release.await(10, TimeUnit.SECONDS));
            }
            return ok;
        }).when(rLock).tryLock();

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> threadA = pool.submit(() -> messageService.startManualPageBranch(1L, req));
            assertTrue(acquired.await(5, TimeUnit.SECONDS));
            Future<ServiceException> threadB = pool.submit(() -> {
                try {
                    messageService.startManualPageBranch(1L, req);
                    return null;
                } catch (ServiceException e) {
                    return e;
                }
            });
            ServiceException exception = threadB.get(5, TimeUnit.SECONDS);
            assertNotNull(exception, "持锁期间并发触发必须失败");
            assertEquals(MANUAL_BRANCH_ALREADY_STARTED.getCode(), exception.getCode());

            release.countDown();
            threadA.get(10, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        assertTrue(branchStarted(procInstId));
        assertEquals(1, activeTasks(procInstId).stream()
                .filter(t -> NodeCodeConstants.MANUAL_PAGE_PRODUCTION_ASSIGN.equals(t.getFormKey())).count());
        assertEquals(2, activeTasks(procInstId).size());
    }

    // ========== 验收 2：补拍中断 AI 生成 + 进补拍节点 + 重建触发节点 ==========

    @Test
    public void testReshoot_fromImageGeneration_cancelsAiTasksAndEntersReshoot() {
        deploy(RESHOOT_FIXTURE);
        Long processId = createProcess("BK-MSG-RS-001");
        String procInstId = procInstId(processId);
        approve(procInstId, NodeCodeConstants.STILL_PHOTO);
        Task generation = onlyTask(procInstId);
        assertEquals(NodeCodeConstants.IMAGE_GENERATION, generation.getFormKey());

        AiGenerationTaskDO running = insertAiTask(processId, NodeCodeConstants.IMAGE_GENERATION,
                AiGenerationStatusEnum.RUNNING.getStatus(), "req-rs-running");
        AiGenerationTaskDO pending = insertAiTask(processId, NodeCodeConstants.IMAGE_GENERATION,
                AiGenerationStatusEnum.PENDING.getStatus(), "req-rs-pending");
        AiGenerationTaskDO succeeded = insertAiTask(processId, NodeCodeConstants.IMAGE_GENERATION,
                AiGenerationStatusEnum.SUCCEEDED.getStatus(), "req-rs-succeeded");
        AiGenerationTaskDO otherNode = insertAiTask(processId, NodeCodeConstants.IMAGE_GENERATION_AFTER_L1,
                AiGenerationStatusEnum.RUNNING.getStatus(), "req-rs-other-node");

        messageService.requestStillPhotoReshoot(1L, reshootReq(processId, generation.getId()));

        assertEquals(AiGenerationStatusEnum.CANCELED.getStatus(), aiStatus(running.getId()));
        assertEquals(AiGenerationStatusEnum.CANCELED.getStatus(), aiStatus(pending.getId()));
        // 终态不可逆 + 只取消触发节点的任务
        assertEquals(AiGenerationStatusEnum.SUCCEEDED.getStatus(), aiStatus(succeeded.getId()));
        assertEquals(AiGenerationStatusEnum.RUNNING.getStatus(), aiStatus(otherNode.getId()));

        // 中断型边界消息：被附着的生成任务已取消，流程停在补拍节点
        assertNull(flowableTaskService.createTaskQuery().taskId(generation.getId()).singleResult());
        Task reshoot = onlyTask(procInstId);
        assertEquals(NodeCodeConstants.STILL_PHOTO_RESHOOT, reshoot.getFormKey());
        assertEquals("stillPhotoReshoot", reshoot.getTaskDefinitionKey());
        assertEquals(NodeCodeConstants.IMAGE_GENERATION,
                runtimeService.getVariable(procInstId, "stillPhotoReshootReturnNode"));
        assertEquals("9", runtimeService.getVariable(procInstId, "reshootAssignee"));
    }

    @Test
    public void testReshoot_complete_rebuildsTriggeringGenerationNodeSkippingReview() {
        deploy(RESHOOT_FIXTURE);
        Long processId = createProcess("BK-MSG-RS-002");
        String procInstId = procInstId(processId);
        approve(procInstId, NodeCodeConstants.STILL_PHOTO);
        Task generation = onlyTask(procInstId);
        messageService.requestStillPhotoReshoot(1L, reshootReq(processId, generation.getId()));
        Task reshoot = onlyTask(procInstId);

        launchTaskService.completeTask(1L, completeReq(reshoot.getId(), NodeDecisionConstants.APPROVE));

        Task rebuilt = onlyTask(procInstId);
        assertEquals(NodeCodeConstants.IMAGE_GENERATION, rebuilt.getFormKey());
        assertEquals("imageGeneration", rebuilt.getTaskDefinitionKey());
        assertNotEquals(generation.getId(), rebuilt.getId(), "应为重建的新任务");
        // 直接重建生成节点，不走审核
        assertTrue(activeTasks(procInstId).stream()
                .noneMatch(t -> NodeCodeConstants.IMAGE_REVIEW_L1.equals(t.getFormKey())));
        assertNull(runtimeService.getVariable(procInstId, "stillPhotoReshootReturnNode"));
    }

    @Test
    public void testReshoot_fromImageGenerationAfterL1_returnsToAfterL1Node() {
        deploy(RESHOOT_FIXTURE);
        Long processId = createProcess("BK-MSG-RS-003");
        String procInstId = procInstId(processId);
        approve(procInstId, NodeCodeConstants.STILL_PHOTO);
        approve(procInstId, NodeCodeConstants.IMAGE_GENERATION);
        approve(procInstId, NodeCodeConstants.IMAGE_REVIEW_L1);
        Task generation = onlyTask(procInstId);
        assertEquals(NodeCodeConstants.IMAGE_GENERATION_AFTER_L1, generation.getFormKey());
        AiGenerationTaskDO running = insertAiTask(processId, NodeCodeConstants.IMAGE_GENERATION_AFTER_L1,
                AiGenerationStatusEnum.RUNNING.getStatus(), "req-rs-l1-running");

        messageService.requestStillPhotoReshoot(1L, reshootReq(processId, generation.getId()));

        assertEquals(AiGenerationStatusEnum.CANCELED.getStatus(), aiStatus(running.getId()));
        assertNull(flowableTaskService.createTaskQuery().taskId(generation.getId()).singleResult());
        assertEquals(NodeCodeConstants.IMAGE_GENERATION_AFTER_L1,
                runtimeService.getVariable(procInstId, "stillPhotoReshootReturnNode"));
        Task reshoot = onlyTask(procInstId);
        assertEquals(NodeCodeConstants.STILL_PHOTO_RESHOOT, reshoot.getFormKey());

        launchTaskService.completeTask(1L, completeReq(reshoot.getId(), NodeDecisionConstants.APPROVE));
        Task rebuilt = onlyTask(procInstId);
        assertEquals(NodeCodeConstants.IMAGE_GENERATION_AFTER_L1, rebuilt.getFormKey());
        assertEquals("imageGenerationAfterL1", rebuilt.getTaskDefinitionKey());
    }

    @Test
    public void testReshoot_nonWhitelistNode_rejectedWithoutSideEffect() {
        deploy(RESHOOT_FIXTURE);
        Long processId = createProcess("BK-MSG-RS-004");
        String procInstId = procInstId(processId);
        Task stillPhoto = onlyTask(procInstId);
        AiGenerationTaskDO running = insertAiTask(processId, NodeCodeConstants.STILL_PHOTO,
                AiGenerationStatusEnum.RUNNING.getStatus(), "req-rs-invalid");

        assertServiceException(() -> messageService.requestStillPhotoReshoot(1L,
                reshootReq(processId, stillPhoto.getId())), RESHOOT_NODE_INVALID);
        assertEquals(AiGenerationStatusEnum.RUNNING.getStatus(), aiStatus(running.getId()));
        assertEquals(List.of(stillPhoto.getId()), activeTasks(procInstId).stream().map(Task::getId).toList());

        approve(procInstId, NodeCodeConstants.STILL_PHOTO);
        approve(procInstId, NodeCodeConstants.IMAGE_GENERATION);
        Task reviewL1 = onlyTask(procInstId);
        assertEquals(NodeCodeConstants.IMAGE_REVIEW_L1, reviewL1.getFormKey());
        assertServiceException(() -> messageService.requestStillPhotoReshoot(1L,
                reshootReq(processId, reviewL1.getId())), RESHOOT_NODE_INVALID);
        assertEquals(List.of(reviewL1.getId()), activeTasks(procInstId).stream().map(Task::getId).toList());
        assertNull(runtimeService.getVariable(procInstId, "reshootAssignee"));
    }

    @Test
    public void testReshoot_taskFromAnotherProcess_rejectedWithoutSideEffect() {
        deploy(RESHOOT_FIXTURE);
        Long processA = createProcess("BK-MSG-RS-XPROC-A");
        Long processB = createProcess("BK-MSG-RS-XPROC-B");
        approve(procInstId(processA), NodeCodeConstants.STILL_PHOTO);
        approve(procInstId(processB), NodeCodeConstants.STILL_PHOTO);
        Task taskOfB = onlyTask(procInstId(processB));
        AiGenerationTaskDO running = insertAiTask(processB, NodeCodeConstants.IMAGE_GENERATION,
                AiGenerationStatusEnum.RUNNING.getStatus(), "req-rs-xproc-running");

        assertServiceException(() -> messageService.requestStillPhotoReshoot(1L,
                reshootReq(processA, taskOfB.getId())), TRIGGER_TASK_PROCESS_MISMATCH);

        assertEquals(AiGenerationStatusEnum.RUNNING.getStatus(), aiStatus(running.getId()));
        assertNull(runtimeService.getVariable(procInstId(processA), "reshootAssignee"));
        assertEquals(List.of(taskOfB.getId()), activeTasks(procInstId(processB)).stream().map(Task::getId).toList());
        assertEquals(NodeCodeConstants.IMAGE_GENERATION, onlyTask(procInstId(processA)).getFormKey());
    }

    @Test
    public void testReshoot_unknownTask_rejected() {
        deploy(RESHOOT_FIXTURE);
        Long processId = createProcess("BK-MSG-RS-005");
        assertServiceException(() -> messageService.requestStillPhotoReshoot(1L,
                reshootReq(processId, "task-not-exists")), RESHOOT_NODE_INVALID);
    }

    // ========== 验收 3：终止写三要素 + B3 事件子流程正常结束 + 幂等 ==========

    @Test
    public void testTerminate_writesThreeFieldsAndCompletesThroughEventSubprocess() {
        Long processId = atCopyOutput("BK-MSG-TM-001");
        String procInstId = procInstId(processId);

        messageService.terminate(1L, processId, "款式取消");

        LaunchProcessDO process = processMapper.selectById(processId);
        assertEquals(LaunchProcessStatusEnum.TERMINATED.getStatus(), process.getStatus());
        assertEquals("款式取消", process.getTerminationReason());
        assertEquals("1", process.getTerminatedBy());
        assertNotNull(process.getTerminatedAt());
        HistoricProcessInstance historic = historyService.createHistoricProcessInstanceQuery()
                .processInstanceId(procInstId).singleResult();
        assertNotNull(historic);
        assertNotNull(historic.getEndTime());
        assertEquals(1, historyService.createHistoricActivityInstanceQuery()
                .processInstanceId(procInstId).activityId("terminateProcessEnd").finished().count());
        assertTrue(activeTasks(procInstId).isEmpty());
    }

    @Test
    public void testTerminate_idempotent_secondCallKeepsFirstTermination() {
        Long processId = atCopyOutput("BK-MSG-TM-002");
        String procInstId = procInstId(processId);
        messageService.terminate(1L, processId, "首次终止");
        LaunchProcessDO first = processMapper.selectById(processId);

        assertDoesNotThrow(() -> messageService.terminate(2L, processId, "二次终止"));

        LaunchProcessDO second = processMapper.selectById(processId);
        assertEquals(LaunchProcessStatusEnum.TERMINATED.getStatus(), second.getStatus());
        assertEquals("首次终止", second.getTerminationReason());
        assertEquals("1", second.getTerminatedBy());
        assertEquals(first.getTerminatedAt(), second.getTerminatedAt());
        assertNull(runtimeService.createProcessInstanceQuery().processInstanceId(procInstId).singleResult());
    }

    @Test
    public void testTerminate_withRunningManualBranch_deletesBranchTasksToo() {
        Long processId = atCopyOutput("BK-MSG-TM-003");
        String procInstId = procInstId(processId);
        Task main = onlyTask(procInstId);
        messageService.startManualPageBranch(1L, branchReq(processId, main.getId()));
        assertEquals(2, activeTasks(procInstId).size());

        messageService.terminate(1L, processId, "整单终止");

        assertEquals(LaunchProcessStatusEnum.TERMINATED.getStatus(), processMapper.selectById(processId).getStatus());
        assertNull(runtimeService.createProcessInstanceQuery().processInstanceId(procInstId).singleResult());
        assertTrue(activeTasks(procInstId).isEmpty());
    }

    @Test
    public void testTerminate_processNotExists() {
        assertServiceException(() -> messageService.terminate(1L, 999L, "不存在"), LAUNCH_PROCESS_NOT_EXISTS);
    }

    @Test
    public void testTerminate_afterReshoot_deletesInstance() {
        deploy(RESHOOT_FIXTURE);
        Long processId = createProcess("BK-MSG-TM-004");
        String procInstId = procInstId(processId);
        approve(procInstId, NodeCodeConstants.STILL_PHOTO);
        Task generation = onlyTask(procInstId);
        messageService.requestStillPhotoReshoot(1L, reshootReq(processId, generation.getId()));

        messageService.terminate(1L, processId, "补拍中终止");

        assertEquals(LaunchProcessStatusEnum.TERMINATED.getStatus(), processMapper.selectById(processId).getStatus());
        assertNull(runtimeService.createProcessInstanceQuery().processInstanceId(procInstId).singleResult());
        assertTrue(activeTasks(procInstId).isEmpty());
    }

}