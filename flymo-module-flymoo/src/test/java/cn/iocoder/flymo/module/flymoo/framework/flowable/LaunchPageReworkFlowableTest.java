package cn.iocoder.flymo.module.flymoo.framework.flowable;

import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.LaunchProcessCreateReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.LaunchTargetDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.CompleteTaskReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.LaunchTaskDetailRespDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.process.LaunchProcessDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.process.LaunchProcessMapper;
import cn.iocoder.flymo.module.flymoo.enums.NodeCodeConstants;
import cn.iocoder.flymo.module.flymoo.enums.NodeDecisionConstants;
import cn.iocoder.flymo.module.flymoo.enums.PageReworkRouteEnum;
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
import java.util.List;
import java.util.Map;

import static cn.iocoder.flymo.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.PAGE_REWORK_ROUTE_INVALID;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.TASK_DECISION_INVALID;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 014 页面整改路线集成测试：真实 Flowable 引擎 + H2 + 整改网关 BPMN 夹具。
 *
 * <p>覆盖：页面制作 RETURN 置 pageReworkMode=true 并路由到搭配方案输出；四条路线各命中专属分支节点
 * （按 taskDefinitionKey 断言，哨兵 default 分支不得命中）；STILL_PHOTO 置 STILL_PHOTO_RUNNING 且
 * 强制跳过视频脚本；进入页面制作分发清 pageReworkMode=false / pageReworkRoute=''；再次驳回可重新置位。</p>
 *
 * <p>needVideoScriptProduction 传 true，使「跳过视频脚本」只能由 STILL_PHOTO_RUNNING 条件触发，
 * 排除「本就不需要脚本」的假阳性。</p>
 */
@Sql(scripts = "/sql/create_tables.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
@Sql(scripts = "/sql/clean.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
public class LaunchPageReworkFlowableTest extends BaseFlymooFlowableUnitTest {

    private static final String FIXTURE = "bpmn/flymoo-test-page-rework.bpmn20.xml";
    private static final String DEFAULT_SENTINEL = "reworkRouteDefaultHold";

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

    private Long createProcess(String businessKey) {
        LaunchProcessCreateReqDTO req = new LaunchProcessCreateReqDTO();
        req.setBusinessKey(businessKey);
        req.setDevelopYear("2026");
        req.setSeason("夏");
        req.setMainPlatform("TAOBAO");
        req.setKeyStyle(false);
        req.setSampleDeliveryStartTime(LocalDateTime.of(2026, 11, 20, 10, 0));
        req.setAssignees(Map.of());
        req.setStylingPlanReviewerIds(List.of(1L));
        req.setPageReviewerIds(List.of(5L));
        LaunchTargetDTO target = new LaunchTargetDTO();
        target.setPlatformCode("TAOBAO");
        target.setAssignee(6L);
        target.setDeadline(LocalDateTime.of(2026, 12, 1, 0, 0));
        req.setLaunchTargets(List.of(target));
        req.setNeedStillImageColorCorrection(true);
        req.setNeedVideoScriptProduction(true);
        return processService.create(1L, req);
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

    private CompleteTaskReqDTO routeReq(String taskId, String route) {
        CompleteTaskReqDTO req = completeReq(taskId, NodeDecisionConstants.APPROVE);
        req.setPageReworkRoute(route);
        return req;
    }

    private boolean reworkMode(String procInstId) {
        return Boolean.TRUE.equals(runtimeService.getVariable(procInstId, "pageReworkMode"));
    }

    private Object reworkRoute(String procInstId) {
        return runtimeService.getVariable(procInstId, "pageReworkRoute");
    }

    /** 页面制作 RETURN → 搭配方案输出（整改态已置位） */
    private String reworkStylingOutput(String businessKey) {
        deploy(FIXTURE);
        String procInstId = procInstId(createProcess(businessKey));
        Task pageProduction = onlyTask(procInstId);
        assertEquals(NodeCodeConstants.PAGE_PRODUCTION, pageProduction.getFormKey());
        taskService.completeTask(1L, completeReq(pageProduction.getId(),
                NodeDecisionConstants.RETURN_STYLING_PLAN_OUTPUT));
        assertEquals(NodeCodeConstants.STYLING_PLAN_OUTPUT, onlyTask(procInstId).getFormKey());
        return procInstId;
    }

    /** 提交整改路线，返回流程停在的分支节点 */
    private Task submitRoute(String procInstId, String route) {
        Task stylingOutput = taskByNode(procInstId, NodeCodeConstants.STYLING_PLAN_OUTPUT);
        taskService.completeTask(1L, routeReq(stylingOutput.getId(), route));
        return onlyTask(procInstId);
    }

    private void assertReworkCleared(String procInstId) {
        assertEquals(false, runtimeService.getVariable(procInstId, "pageReworkMode"));
        assertEquals("", reworkRoute(procInstId));
    }

    // ========== 验收 1：页面制作 RETURN → pageReworkMode=true + 搭配方案输出 ==========

    @Test
    public void testPageProductionReturn_setsReworkMode_routesToStylingPlanOutput() {
        deploy(FIXTURE);
        String procInstId = procInstId(createProcess("BK-PR-RET-001"));

        assertEquals(false, runtimeService.getVariable(procInstId, "pageReworkMode"));
        assertEquals("", reworkRoute(procInstId));
        Task pageProduction = onlyTask(procInstId);
        assertEquals(NodeCodeConstants.PAGE_PRODUCTION, pageProduction.getFormKey());

        taskService.completeTask(1L, completeReq(pageProduction.getId(),
                NodeDecisionConstants.RETURN_STYLING_PLAN_OUTPUT));

        assertEquals(true, runtimeService.getVariable(procInstId, "pageReworkMode"));
        assertEquals("", reworkRoute(procInstId));
        Task stylingOutput = onlyTask(procInstId);
        assertEquals(NodeCodeConstants.STYLING_PLAN_OUTPUT, stylingOutput.getFormKey());
        assertEquals("stylingPlanOutput", stylingOutput.getTaskDefinitionKey());
    }

    // ========== 验收 2：四条路线各命中专属分支（不得落 default 哨兵） ==========

    @Test
    public void testRouteCopy_hitsCopyBranch() {
        String procInstId = reworkStylingOutput("BK-PR-COPY-001");
        Task branch = submitRoute(procInstId, PageReworkRouteEnum.COPY.getRoute());

        assertEquals("copyRework", branch.getTaskDefinitionKey());
        assertEquals(NodeCodeConstants.COPY_OUTPUT, branch.getFormKey());
        assertNotEquals(DEFAULT_SENTINEL, branch.getTaskDefinitionKey());
        assertEquals(PageReworkRouteEnum.COPY.getRoute(), reworkRoute(procInstId));
        assertTrue(reworkMode(procInstId));

        taskService.completeTask(1L, completeReq(branch.getId(), NodeDecisionConstants.APPROVE));
        assertEquals(NodeCodeConstants.PAGE_PRODUCTION_ASSIGN, onlyTask(procInstId).getFormKey());
        assertReworkCleared(procInstId);
    }

    @Test
    public void testRouteStillImageRetouch_hitsStillImageBranch() {
        String procInstId = reworkStylingOutput("BK-PR-SIR-001");
        Task branch = submitRoute(procInstId, PageReworkRouteEnum.STILL_IMAGE_RETOUCH.getRoute());

        assertEquals("stillImageRetouchRework", branch.getTaskDefinitionKey());
        assertEquals(NodeCodeConstants.STILL_IMAGE_RETOUCH_ASSIGN, branch.getFormKey());
        assertNotEquals(DEFAULT_SENTINEL, branch.getTaskDefinitionKey());
        assertEquals(PageReworkRouteEnum.STILL_IMAGE_RETOUCH.getRoute(), reworkRoute(procInstId));

        taskService.completeTask(1L, completeReq(branch.getId(), NodeDecisionConstants.APPROVE));
        assertEquals(NodeCodeConstants.PAGE_PRODUCTION_ASSIGN, onlyTask(procInstId).getFormKey());
        assertReworkCleared(procInstId);
    }

    @Test
    public void testRouteStylingPlanReview_hitsFullRedoBranch() {
        String procInstId = reworkStylingOutput("BK-PR-SPR-001");
        Task branch = submitRoute(procInstId, PageReworkRouteEnum.STYLING_PLAN_REVIEW.getRoute());

        assertEquals("stylingPlanRework", branch.getTaskDefinitionKey());
        assertEquals(NodeCodeConstants.STYLING_PLAN_REVIEW, branch.getFormKey());
        assertNotEquals(DEFAULT_SENTINEL, branch.getTaskDefinitionKey());
        assertEquals(PageReworkRouteEnum.STYLING_PLAN_REVIEW.getRoute(), reworkRoute(procInstId));

        taskService.completeTask(1L, completeReq(branch.getId(), NodeDecisionConstants.APPROVE));
        assertEquals(NodeCodeConstants.PAGE_PRODUCTION_ASSIGN, onlyTask(procInstId).getFormKey());
        assertReworkCleared(procInstId);
    }

    @Test
    public void testRouteStillPhoto_hitsStillPhotoBranch() {
        String procInstId = reworkStylingOutput("BK-PR-SP-001");
        Task branch = submitRoute(procInstId, PageReworkRouteEnum.STILL_PHOTO.getRoute());

        assertEquals("stillPhotoRework", branch.getTaskDefinitionKey());
        assertEquals(NodeCodeConstants.STILL_PHOTO, branch.getFormKey());
        assertNotEquals(DEFAULT_SENTINEL, branch.getTaskDefinitionKey());
        // 连线把用户选择的 STILL_PHOTO 切换为内部态 STILL_PHOTO_RUNNING
        assertEquals(PageReworkRouteEnum.STILL_PHOTO_RUNNING.getRoute(), reworkRoute(procInstId));
        assertTrue(reworkMode(procInstId));
    }

    // ========== 验收 3：STILL_PHOTO 强制跳过视频脚本 ==========

    @Test
    public void testRouteStillPhoto_skipsVideoScript() {
        String procInstId = reworkStylingOutput("BK-PR-SP-002");
        // 需要视频脚本为 true：跳过只能由 STILL_PHOTO_RUNNING 条件造成
        assertEquals(true, runtimeService.getVariable(procInstId, "needVideoScriptProduction"));

        Task stillPhoto = submitRoute(procInstId, PageReworkRouteEnum.STILL_PHOTO.getRoute());
        assertEquals(PageReworkRouteEnum.STILL_PHOTO_RUNNING.getRoute(), reworkRoute(procInstId));

        taskService.completeTask(1L, completeReq(stillPhoto.getId(), NodeDecisionConstants.APPROVE));

        assertTrue(activeTasks(procInstId).stream()
                .noneMatch(t -> NodeCodeConstants.VIDEO_SCRIPT_PRODUCTION.equals(t.getFormKey())));
        assertEquals(NodeCodeConstants.PAGE_PRODUCTION_ASSIGN, onlyTask(procInstId).getFormKey());
        assertReworkCleared(procInstId);
    }

    /** 对照组：同一夹具同一网关，非 STILL_PHOTO_RUNNING 时视频脚本照常创建，证明跳过条件真的生效 */
    @Test
    public void testVideoScript_notSkippedWhenNotStillPhotoRunning() {
        String procInstId = reworkStylingOutput("BK-PR-SP-003");
        Task stillPhoto = submitRoute(procInstId, PageReworkRouteEnum.STILL_PHOTO.getRoute());

        runtimeService.setVariable(procInstId, "pageReworkMode", false);
        runtimeService.setVariable(procInstId, "pageReworkRoute", "");
        taskService.completeTask(1L, completeReq(stillPhoto.getId(), NodeDecisionConstants.APPROVE));

        assertEquals(NodeCodeConstants.VIDEO_SCRIPT_PRODUCTION, onlyTask(procInstId).getFormKey());
    }

    // ========== 验收 4：进入页面制作分发清除整改态；再次驳回可重新置位 ==========

    @Test
    public void testReReturn_resetsReworkModeAndReroutes() {
        String procInstId = reworkStylingOutput("BK-PR-AGAIN-001");
        Task copy = submitRoute(procInstId, PageReworkRouteEnum.COPY.getRoute());
        taskService.completeTask(1L, completeReq(copy.getId(), NodeDecisionConstants.APPROVE));

        Task assign = onlyTask(procInstId);
        assertEquals(NodeCodeConstants.PAGE_PRODUCTION_ASSIGN, assign.getFormKey());
        assertReworkCleared(procInstId);

        taskService.completeTask(1L, completeReq(assign.getId(), NodeDecisionConstants.APPROVE));
        Task pageProduction = onlyTask(procInstId);
        assertEquals(NodeCodeConstants.PAGE_PRODUCTION, pageProduction.getFormKey());
        assertFalse(reworkMode(procInstId));

        // 再次驳回：整改态重新置位，且可改选另一条路线
        taskService.completeTask(1L, completeReq(pageProduction.getId(),
                NodeDecisionConstants.RETURN_STYLING_PLAN_OUTPUT));
        assertTrue(reworkMode(procInstId));
        assertEquals("", reworkRoute(procInstId));
        assertEquals(NodeCodeConstants.STYLING_PLAN_OUTPUT, onlyTask(procInstId).getFormKey());

        Task second = submitRoute(procInstId, PageReworkRouteEnum.STILL_IMAGE_RETOUCH.getRoute());
        assertEquals("stillImageRetouchRework", second.getTaskDefinitionKey());
        taskService.completeTask(1L, completeReq(second.getId(), NodeDecisionConstants.APPROVE));
        assertEquals(NodeCodeConstants.PAGE_PRODUCTION_ASSIGN, onlyTask(procInstId).getFormKey());
        assertReworkCleared(procInstId);
    }

    // ========== 路线校验：整改模式下空白 / 内部态 / 未知值一律拒绝 ==========

    @Test
    public void testReworkSubmit_blankRouteRejected() {
        String procInstId = reworkStylingOutput("BK-PR-INV-001");
        Task stylingOutput = taskByNode(procInstId, NodeCodeConstants.STYLING_PLAN_OUTPUT);

        assertServiceException(() -> taskService.completeTask(1L,
                routeReq(stylingOutput.getId(), null)), PAGE_REWORK_ROUTE_INVALID);
        assertServiceException(() -> taskService.completeTask(1L,
                routeReq(stylingOutput.getId(), "")), PAGE_REWORK_ROUTE_INVALID);

        assertNotNull(flowableTaskService.createTaskQuery().taskId(stylingOutput.getId()).singleResult());
        assertTrue(reworkMode(procInstId));
        assertEquals("", reworkRoute(procInstId));
    }

    @Test
    public void testReworkSubmit_internalRunningRouteRejected() {
        String procInstId = reworkStylingOutput("BK-PR-INV-002");
        Task stylingOutput = taskByNode(procInstId, NodeCodeConstants.STYLING_PLAN_OUTPUT);

        assertServiceException(() -> taskService.completeTask(1L,
                routeReq(stylingOutput.getId(), PageReworkRouteEnum.STILL_PHOTO_RUNNING.getRoute())),
                PAGE_REWORK_ROUTE_INVALID);
        assertNotNull(flowableTaskService.createTaskQuery().taskId(stylingOutput.getId()).singleResult());
    }

    @Test
    public void testReworkSubmit_unknownRouteRejected() {
        String procInstId = reworkStylingOutput("BK-PR-INV-003");
        Task stylingOutput = taskByNode(procInstId, NodeCodeConstants.STYLING_PLAN_OUTPUT);

        assertServiceException(() -> taskService.completeTask(1L,
                routeReq(stylingOutput.getId(), "NOT_A_ROUTE")), PAGE_REWORK_ROUTE_INVALID);
        assertNotNull(flowableTaskService.createTaskQuery().taskId(stylingOutput.getId()).singleResult());
    }

    @Test
    public void testReworkSubmit_returnDecisionRejected() {
        String procInstId = reworkStylingOutput("BK-PR-INV-004");
        Task stylingOutput = taskByNode(procInstId, NodeCodeConstants.STYLING_PLAN_OUTPUT);

        // 输出节点只提交，不驳回（驳回由审核节点发起）
        CompleteTaskReqDTO req = routeReq(stylingOutput.getId(), PageReworkRouteEnum.COPY.getRoute());
        req.setDecision(NodeDecisionConstants.RETURN_PAGE_PRODUCTION_ASSIGN);
        assertServiceException(() -> taskService.completeTask(1L, req), TASK_DECISION_INVALID);
    }

    /** 非整改提交：路线值无关紧要，不因非法路线被拒 */
    @Test
    public void testNonReworkSubmit_ignoresRoute() {
        String procInstId = reworkStylingOutput("BK-PR-NORMAL-001");
        Task stylingOutput = taskByNode(procInstId, NodeCodeConstants.STYLING_PLAN_OUTPUT);
        runtimeService.setVariable(procInstId, "pageReworkMode", false);

        taskService.completeTask(1L, routeReq(stylingOutput.getId(), "NOT_A_ROUTE"));
        // 非整改模式不写路线变量，保持连线置位的空串
        assertEquals("", reworkRoute(procInstId));
        assertEquals(DEFAULT_SENTINEL, onlyTask(procInstId).getTaskDefinitionKey());
    }

    // ========== 任务详情整改读模型（供前端整改提示 / 路线选择 / 分发来源展示） ==========

    @Test
    public void testTaskDetail_reworkReadModel() {
        String procInstId = reworkStylingOutput("BK-PR-DETAIL-001");
        Task stylingOutput = taskByNode(procInstId, NodeCodeConstants.STYLING_PLAN_OUTPUT);
        LaunchTaskDetailRespDTO detail = taskService.getTaskDetail(1L, stylingOutput.getId());
        assertEquals(true, detail.getPageReworkMode());
        assertEquals("", detail.getPageReworkRoute());
        assertEquals(List.of(NodeDecisionConstants.APPROVE), detail.getAllowedDecisions());

        taskService.completeTask(1L, routeReq(stylingOutput.getId(), PageReworkRouteEnum.STILL_PHOTO.getRoute()));
        Task stillPhoto = onlyTask(procInstId);
        LaunchTaskDetailRespDTO photoDetail = taskService.getTaskDetail(1L, stillPhoto.getId());
        assertEquals(true, photoDetail.getPageReworkMode());
        assertEquals(PageReworkRouteEnum.STILL_PHOTO_RUNNING.getRoute(), photoDetail.getPageReworkRoute());

        taskService.completeTask(1L, completeReq(stillPhoto.getId(), NodeDecisionConstants.APPROVE));
        Task assign = onlyTask(procInstId);
        assertEquals(NodeCodeConstants.PAGE_PRODUCTION_ASSIGN, assign.getFormKey());
        LaunchTaskDetailRespDTO assignDetail = taskService.getTaskDetail(1L, assign.getId());
        assertEquals(false, assignDetail.getPageReworkMode());
        assertEquals("", assignDetail.getPageReworkRoute());
    }

}