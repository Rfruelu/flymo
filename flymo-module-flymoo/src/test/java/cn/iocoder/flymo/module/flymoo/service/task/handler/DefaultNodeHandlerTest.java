package cn.iocoder.flymo.module.flymoo.service.task.handler;

import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.CompleteTaskReqDTO;
import cn.iocoder.flymo.module.flymoo.enums.NodeDecisionConstants;
import org.flowable.task.api.Task;
import org.junit.jupiter.api.Test;

import static cn.iocoder.flymo.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.TASK_DECISION_INVALID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link DefaultNodeHandler} 的单元测试
 */
public class DefaultNodeHandlerTest {

    private final DefaultNodeHandler handler = new DefaultNodeHandler();

    private Task mockTask(String taskDefinitionKey) {
        Task task = mock(Task.class);
        when(task.getTaskDefinitionKey()).thenReturn(taskDefinitionKey);
        return task;
    }

    @Test
    public void testValidate_approve() {
        CompleteTaskReqDTO req = new CompleteTaskReqDTO();
        req.setDecision(NodeDecisionConstants.APPROVE);

        assertDoesNotThrow(() -> handler.validate(1L, mockTask("sampleDelivery"), req));
    }

    @Test
    public void testValidate_returnDecision() {
        CompleteTaskReqDTO req = new CompleteTaskReqDTO();
        req.setDecision(NodeDecisionConstants.RETURN_SAMPLE_DELIVERY);

        assertDoesNotThrow(() -> handler.validate(1L, mockTask("confirmSample"), req));
    }

    @Test
    public void testValidate_invalidDecision() {
        CompleteTaskReqDTO req = new CompleteTaskReqDTO();
        req.setDecision("WHATEVER");

        assertServiceException(() -> handler.validate(1L, mockTask("sampleDelivery"), req),
                TASK_DECISION_INVALID);
    }

    @Test
    public void testAllowedDecisions() {
        assertTrue(handler.allowedDecisions(mockTask("sampleDelivery")).contains(NodeDecisionConstants.APPROVE));
        assertTrue(handler.allowedDecisions(mockTask("sampleDelivery")).contains(NodeDecisionConstants.RETURN_SAMPLE_DELIVERY));
        assertTrue(handler.allowedDecisions(mockTask("sampleDelivery")).contains(NodeDecisionConstants.RETURN_MANUAL_PAGE_REVIEW));
    }

    @Test
    public void testBuildVariables_localDecision() {
        CompleteTaskReqDTO req = new CompleteTaskReqDTO();
        req.setDecision(NodeDecisionConstants.APPROVE);

        NodeVariables variables = handler.buildVariables(1L, mockTask("sampleDelivery"), req);

        assertEquals(NodeDecisionConstants.APPROVE, variables.getLocal().get("sampleDeliveryDecision"));
        assertTrue(variables.getGlobal().isEmpty());
    }

    @Test
    public void testPersistOutputs_noop() {
        CompleteTaskReqDTO req = new CompleteTaskReqDTO();
        req.setDecision(NodeDecisionConstants.APPROVE);

        assertDoesNotThrow(() -> handler.persistOutputs(1L, mockTask("sampleDelivery"), req));
    }

}