package cn.iocoder.flymo.module.flymoo.service.task;

import cn.iocoder.flymo.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.CompleteTaskReqDTO;
import cn.iocoder.flymo.module.flymoo.enums.NodeDecisionConstants;
import cn.iocoder.flymo.module.flymoo.service.task.handler.NodeHandler;
import cn.iocoder.flymo.module.flymoo.service.task.handler.NodeVariables;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.task.api.Task;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.Map;

import static org.mockito.Mockito.*;

/**
 * {@link LaunchTaskTxService} 的单元测试
 */
public class LaunchTaskTxServiceTest extends BaseMockitoUnitTest {

    @InjectMocks
    private LaunchTaskTxService txService;

    @Mock
    private TaskService taskService;
    @Mock
    private RuntimeService runtimeService;
    @Mock
    private LaunchTaskRecordService recordService;

    @Mock
    private Task task;
    @Mock
    private NodeHandler handler;

    private CompleteTaskReqDTO buildReq() {
        CompleteTaskReqDTO req = new CompleteTaskReqDTO();
        req.setTaskId("task-1");
        req.setDecision(NodeDecisionConstants.APPROVE);
        return req;
    }

    @Test
    public void testDoComplete_orderAndVariables() {
        when(task.getId()).thenReturn("task-1");
        when(task.getProcessInstanceId()).thenReturn("pi-1");
        CompleteTaskReqDTO req = buildReq();
        NodeVariables variables = new NodeVariables()
                .global("videoReviewApproved", true)
                .local("sampleDeliveryDecision", NodeDecisionConstants.APPROVE);
        when(handler.buildVariables(1L, task, req)).thenReturn(variables);

        txService.doComplete(1L, 100L, task, handler, req);

        InOrder inOrder = inOrder(handler, recordService, runtimeService, taskService);
        inOrder.verify(handler).persistOutputs(100L, task, req);
        inOrder.verify(recordService).saveRecord(1L, 100L, task, req);
        inOrder.verify(handler).buildVariables(1L, task, req);
        inOrder.verify(runtimeService).setVariables("pi-1", Map.of("videoReviewApproved", true));
        inOrder.verify(taskService).complete("task-1", Map.of("sampleDeliveryDecision", NodeDecisionConstants.APPROVE), false);
    }

    @Test
    public void testDoComplete_emptyGlobal_skipSetVariables() {
        when(task.getId()).thenReturn("task-1");
        lenient().when(task.getProcessInstanceId()).thenReturn("pi-1");
        CompleteTaskReqDTO req = buildReq();
        when(handler.buildVariables(1L, task, req)).thenReturn(new NodeVariables()
                .local("sampleDeliveryDecision", NodeDecisionConstants.APPROVE));

        txService.doComplete(1L, 100L, task, handler, req);

        verify(runtimeService, never()).setVariables(anyString(), anyMap());
        verify(taskService).complete(eq("task-1"), anyMap(), eq(false));
    }

}