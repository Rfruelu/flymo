package cn.iocoder.flymo.module.flymoo.service.task.handler;

import cn.iocoder.flymo.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.CompleteTaskReqDTO;
import cn.iocoder.flymo.module.flymoo.enums.NodeCodeConstants;
import cn.iocoder.flymo.module.flymoo.enums.NodeDecisionConstants;
import cn.iocoder.flymo.module.flymoo.enums.PageReworkRouteEnum;
import org.flowable.engine.RuntimeService;
import org.flowable.task.api.Task;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.List;
import java.util.Set;

import static cn.iocoder.flymo.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.PAGE_REWORK_ROUTE_INVALID;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.TASK_DECISION_INVALID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link StylingPlanOutputHandler} 单元测试：提交节点仅 APPROVE；整改模式下路线必填且限四条可选值，
 * 非整改模式忽略路线；路线透传写全局作用域，pageReworkMode 由 BPMN 连线独占（处理器不写）。
 */
public class StylingPlanOutputHandlerTest extends BaseMockitoUnitTest {

    private static final String PROC_INST_ID = "proc-inst-014";
    private static final String TASK_KEY = "stylingPlanOutput";
    private static final String REWORK_MODE = "pageReworkMode";
    private static final String REWORK_ROUTE = "pageReworkRoute";

    @Mock
    private RuntimeService runtimeService;

    @InjectMocks
    private StylingPlanOutputHandler handler;

    private Task mockTask() {
        Task task = mock(Task.class);
        when(task.getProcessInstanceId()).thenReturn(PROC_INST_ID);
        return task;
    }

    /** buildVariables 额外需要 taskDefinitionKey 拼决定变量名 */
    private Task mockTaskWithKey() {
        Task task = mockTask();
        when(task.getTaskDefinitionKey()).thenReturn(TASK_KEY);
        return task;
    }

    private void reworkMode(boolean enabled) {
        when(runtimeService.getVariable(PROC_INST_ID, REWORK_MODE)).thenReturn(enabled);
    }

    private CompleteTaskReqDTO req(String decision, String route) {
        CompleteTaskReqDTO req = new CompleteTaskReqDTO();
        req.setDecision(decision);
        req.setPageReworkRoute(route);
        return req;
    }

    @Test
    public void testSupportedNodeCodes() {
        assertEquals(Set.of(NodeCodeConstants.STYLING_PLAN_OUTPUT), handler.supportedNodeCodes());
    }

    @Test
    public void testAllowedDecisions_submitOnly() {
        assertEquals(List.of(NodeDecisionConstants.APPROVE), handler.allowedDecisions(mock(Task.class)));
    }

    @Test
    public void testValidate_reworkMode_acceptsFourSelectableRoutes() {
        reworkMode(true);
        for (String route : PageReworkRouteEnum.selectableRoutes()) {
            assertDoesNotThrow(() -> handler.validate(1L, mockTask(),
                    req(NodeDecisionConstants.APPROVE, route)));
        }
        assertEquals(4, PageReworkRouteEnum.selectableRoutes().size());
    }

    @Test
    public void testValidate_reworkMode_rejectsNullAndBlank() {
        reworkMode(true);
        assertServiceException(() -> handler.validate(1L, mockTask(),
                req(NodeDecisionConstants.APPROVE, null)), PAGE_REWORK_ROUTE_INVALID);
        assertServiceException(() -> handler.validate(1L, mockTask(),
                req(NodeDecisionConstants.APPROVE, "")), PAGE_REWORK_ROUTE_INVALID);
        assertServiceException(() -> handler.validate(1L, mockTask(),
                req(NodeDecisionConstants.APPROVE, "  ")), PAGE_REWORK_ROUTE_INVALID);
    }

    @Test
    public void testValidate_reworkMode_rejectsInternalRunningState() {
        reworkMode(true);
        assertServiceException(() -> handler.validate(1L, mockTask(),
                req(NodeDecisionConstants.APPROVE, PageReworkRouteEnum.STILL_PHOTO_RUNNING.getRoute())),
                PAGE_REWORK_ROUTE_INVALID);
    }

    @Test
    public void testValidate_reworkMode_rejectsUnknownRoute() {
        reworkMode(true);
        assertServiceException(() -> handler.validate(1L, mockTask(),
                req(NodeDecisionConstants.APPROVE, "NOT_A_ROUTE")), PAGE_REWORK_ROUTE_INVALID);
    }

    @Test
    public void testValidate_reworkMode_rejectsReturnDecision() {
        // 决定校验先于路线校验，输出节点任何模式下都只接受 APPROVE
        assertServiceException(() -> handler.validate(1L, mock(Task.class),
                req(NodeDecisionConstants.RETURN_PAGE_PRODUCTION_ASSIGN, PageReworkRouteEnum.COPY.getRoute())),
                TASK_DECISION_INVALID);
    }

    @Test
    public void testValidate_nonReworkMode_ignoresRoute() {
        reworkMode(false);
        assertDoesNotThrow(() -> handler.validate(1L, mockTask(), req(NodeDecisionConstants.APPROVE, null)));
        assertDoesNotThrow(() -> handler.validate(1L, mockTask(),
                req(NodeDecisionConstants.APPROVE, "NOT_A_ROUTE")));
        assertDoesNotThrow(() -> handler.validate(1L, mockTask(),
                req(NodeDecisionConstants.APPROVE, PageReworkRouteEnum.STILL_PHOTO_RUNNING.getRoute())));
    }

    @Test
    public void testValidate_reworkModeVariableAbsent_ignoresRoute() {
        // 变量未初始化（null）等同非整改
        assertDoesNotThrow(() -> handler.validate(1L, mockTask(), req(NodeDecisionConstants.APPROVE, null)));
    }

    @Test
    public void testBuildVariables_reworkMode_passesRouteThroughAtGlobalScope() {
        reworkMode(true);
        NodeVariables vars = handler.buildVariables(1L, mockTaskWithKey(),
                req(NodeDecisionConstants.APPROVE, PageReworkRouteEnum.STILL_PHOTO.getRoute()));

        assertEquals(PageReworkRouteEnum.STILL_PHOTO.getRoute(), vars.getGlobal().get(REWORK_ROUTE));
        assertEquals(NodeDecisionConstants.APPROVE, vars.getLocal().get(TASK_KEY + NodeDecisionConstants.DECISION_SUFFIX));
        assertFalse(vars.getLocal().containsKey(REWORK_ROUTE));
    }

    @Test
    public void testBuildVariables_reworkMode_eachRoutePassedThroughUnchanged() {
        reworkMode(true);
        for (String route : PageReworkRouteEnum.selectableRoutes()) {
            NodeVariables vars = handler.buildVariables(1L, mockTaskWithKey(), req(NodeDecisionConstants.APPROVE, route));
            assertEquals(route, vars.getGlobal().get(REWORK_ROUTE));
        }
    }

    @Test
    public void testBuildVariables_nonReworkMode_writesNoRoute() {
        reworkMode(false);
        NodeVariables vars = handler.buildVariables(1L, mockTaskWithKey(),
                req(NodeDecisionConstants.APPROVE, PageReworkRouteEnum.COPY.getRoute()));

        assertTrue(vars.getGlobal().isEmpty());
        assertEquals(NodeDecisionConstants.APPROVE, vars.getLocal().get(TASK_KEY + NodeDecisionConstants.DECISION_SUFFIX));
    }

    @Test
    public void testBuildVariables_neverWritesReworkMode() {
        reworkMode(true);
        assertFalse(handler.buildVariables(1L, mockTaskWithKey(),
                req(NodeDecisionConstants.APPROVE, PageReworkRouteEnum.COPY.getRoute()))
                .getGlobal().containsKey(REWORK_MODE));
        reworkMode(false);
        assertFalse(handler.buildVariables(1L, mockTaskWithKey(), req(NodeDecisionConstants.APPROVE, null))
                .getGlobal().containsKey(REWORK_MODE));
    }

}