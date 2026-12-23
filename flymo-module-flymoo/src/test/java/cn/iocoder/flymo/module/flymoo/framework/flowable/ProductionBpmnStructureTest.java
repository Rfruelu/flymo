package cn.iocoder.flymo.module.flymoo.framework.flowable;

import cn.iocoder.flymo.module.bpm.framework.flowable.core.candidate.BpmTaskCandidateInvoker;
import cn.iocoder.flymo.module.bpm.framework.flowable.core.candidate.strategy.other.BpmTaskCandidateExpressionStrategy;
import cn.iocoder.flymo.module.bpm.framework.flowable.core.util.BpmnModelUtils;
import org.flowable.bpmn.converter.BpmnXMLConverter;
import org.flowable.bpmn.model.BoundaryEvent;
import org.flowable.bpmn.model.BpmnModel;
import org.flowable.bpmn.model.EndEvent;
import org.flowable.bpmn.model.EventSubProcess;
import org.flowable.bpmn.model.FlowElement;
import org.flowable.bpmn.model.IntermediateCatchEvent;
import org.flowable.bpmn.model.MessageEventDefinition;
import org.flowable.bpmn.model.Process;
import org.flowable.bpmn.model.SequenceFlow;
import org.flowable.bpmn.model.StartEvent;
import org.flowable.bpmn.model.SubProcess;
import org.flowable.bpmn.model.TerminateEventDefinition;
import org.flowable.bpmn.model.TimerEventDefinition;
import org.flowable.bpmn.model.UserTask;
import org.flowable.common.engine.api.io.InputStreamProvider;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProductionBpmnStructureTest {

    private static final String PROCESS_KEY = "flymooApparelProductLaunch";
    private static BpmnModel model;
    private static Process process;

    @BeforeAll
    static void loadProductionBpmn() throws IOException {
        Path bpmnPath = findProductionBpmn();
        byte[] xml = Files.readAllBytes(bpmnPath);
        model = new BpmnXMLConverter().convertToBpmnModel(new InputStreamProvider() {
            @Override
            public InputStream getInputStream() {
                return new java.io.ByteArrayInputStream(xml);
            }
        }, false, false);
        process = model.getProcessById(PROCESS_KEY);
        assertNotNull(process, "生产 BPMN 必须包含流程 " + PROCESS_KEY);
    }

    @Test
    void b1StylingPlanOutputWaitsForBothMediaBranches() {
        FlowElement fork = process.getFlowElement("parallelMediaFork");
        FlowElement join = process.getFlowElement("parallelMediaJoin");
        FlowElement stylingOutput = process.getFlowElement("stylingPlanOutput");
        assertNotNull(fork);
        assertNotNull(join);
        assertNotNull(stylingOutput);

        List<String> forkTargets = outgoingTargets(fork);
        assertFalse(forkTargets.contains("stylingPlanOutput"),
                "并行 fork 不得绕过 join 直接进入搭配方案输出");
        assertEquals(List.of("stylingPlanOutput"), outgoingTargets(join),
                "并行 join 必须只进入搭配方案输出");
        assertTrue(incomingSources(stylingOutput).contains("parallelMediaJoin"),
                "搭配方案输出必须接收 join 的汇聚结果");
    }

    @Test
    void b2ReshootInterruptsBothImageGenerationTasks() {
        assertReshootBoundary("imageGeneration", "requestStillPhotoReshootFromImageGeneration");
        assertReshootBoundary("imageGenerationAfterL1",
                "requestStillPhotoReshootFromImageGenerationAfterL1");
        assertInstanceOf(BoundaryEvent.class,
                process.getFlowElement("requestStillPhotoReshootFromImageGeneration"),
                "首个生图节点的补拍事件必须是可激活的边界事件");
    }

    @Test
    void b3TerminateMessageHasAnInterruptingReceiver() {
        List<EventSubProcess> receivers = process.getFlowElements().stream()
                .filter(EventSubProcess.class::isInstance)
                .map(EventSubProcess.class::cast)
                .filter(subProcess -> hasTerminateMessageStart(subProcess))
                .toList();
        assertEquals(1, receivers.size(), "必须恰好有一个终止消息事件子流程");

        EventSubProcess receiver = receivers.get(0);
        List<EndEvent> terminateEnds = receiver.getFlowElements().stream()
                .filter(EndEvent.class::isInstance)
                .map(EndEvent.class::cast)
                .filter(end -> end.getEventDefinitions().stream()
                        .anyMatch(TerminateEventDefinition.class::isInstance))
                .toList();
        assertEquals(1, terminateEnds.size(), "终止事件子流程必须进入 terminate end");
    }

    @Test
    void b4SecondReviewCanReturnToPostL1Generation() {
        FlowElement reviewGateway = process.getFlowElement("gwImageReviewL2");
        assertNotNull(reviewGateway);
        SequenceFlow returnFlow = process.getFlowElements().stream()
                .filter(SequenceFlow.class::isInstance)
                .map(SequenceFlow.class::cast)
                .filter(flow -> "gwImageReviewL2".equals(flow.getSourceRef()))
                .filter(flow -> "imageGenerationAfterL1".equals(flow.getTargetRef()))
                .filter(flow -> flow.getConditionExpression() != null
                        && flow.getConditionExpression().contains("RETURN_IMAGE_GENERATION"))
                .findFirst()
                .orElse(null);
        assertNotNull(returnFlow, "二审必须允许 RETURN_IMAGE_GENERATION 返回初审后生成节点");
    }

    @Test
    void b5SampleDeliveryStartsOnlyAfterConfiguredTimer() {
        StartEvent start = assertInstanceOf(StartEvent.class, process.getFlowElement("Event_0y1wpew"));
        assertTrue(start.getEventDefinitions().isEmpty(), "流程开始事件不得再绑定空 timer");
        assertEquals(List.of("sampleDeliveryTimerCatch"), outgoingTargets(start));

        IntermediateCatchEvent timer = assertInstanceOf(IntermediateCatchEvent.class,
                process.getFlowElement("sampleDeliveryTimerCatch"));
        TimerEventDefinition definition = timer.getEventDefinitions().stream()
                .filter(TimerEventDefinition.class::isInstance)
                .map(TimerEventDefinition.class::cast)
                .findFirst()
                .orElseThrow();
        assertEquals("${sampleDeliveryStartTime}", definition.getTimeDate());
        assertEquals(List.of("sampleDelivery"), outgoingTargets(timer));
    }

    @Test
    void multiInstanceCandidateParametersResolveRootLevelUserCollections() {
        Map<String, String> expectedCandidateParams = new LinkedHashMap<>();
        expectedCandidateParams.put("stylingPlanReview", "${stylingPlanReviewerIds}");
        expectedCandidateParams.put("pageReview", "${pageReviewerIds}");
        expectedCandidateParams.put("productLaunch", "${productLaunchAssigneeIds}");
        expectedCandidateParams.put("manualPageReview", "${manualPageReviewerIds}");
        expectedCandidateParams.put("manualProductLaunch", "${manualProductLaunchAssigneeIds}");

        expectedCandidateParams.forEach((taskId, expectedParam) -> {
            UserTask task = assertInstanceOf(UserTask.class, findFlowElement(taskId));
            assertEquals(expectedParam, BpmnModelUtils.parseCandidateParam(task),
                    taskId + " 必须在多实例根执行阶段解析出审批人集合");
        });
    }

    @Test
    void platformTasksDelegateAssignmentAndDeadlineToFlymooServices() {
        for (String taskId : List.of("productLaunch", "manualProductLaunch")) {
            UserTask task = assertInstanceOf(UserTask.class, findFlowElement(taskId));
            assertNull(task.getAssignee(), taskId + " 不得引用芋道多实例不提供的集合项变量");
            assertNull(task.getDueDate(), taskId + " 不得引用芋道多实例不提供的集合项变量");
        }
    }

    @Test
    void productionBpmnPassesYudaoTaskCandidateValidation() throws IOException {
        BpmTaskCandidateInvoker invoker = new BpmTaskCandidateInvoker(
                List.of(new BpmTaskCandidateExpressionStrategy()), null);
        invoker.validateBpmnConfig(Files.readAllBytes(findProductionBpmn()));
    }

    private static FlowElement findFlowElement(String id) {
        FlowElement element = process.getFlowElement(id);
        if (element != null) {
            return element;
        }
        return process.getFlowElements().stream()
                .filter(SubProcess.class::isInstance)
                .map(SubProcess.class::cast)
                .map(subProcess -> subProcess.getFlowElement(id))
                .filter(java.util.Objects::nonNull)
                .findFirst()
                .orElse(null);
    }

    private static void assertReshootBoundary(String taskId, String eventId) {
        FlowElement task = process.getFlowElement(taskId);
        assertNotNull(task);
        BoundaryEvent event = assertInstanceOf(BoundaryEvent.class, process.getFlowElement(eventId));
        assertEquals(taskId, event.getAttachedToRefId());
        assertTrue(event.isCancelActivity(), "补拍消息必须中断当前生图任务");
        assertTrue(event.getEventDefinitions().stream()
                        .filter(MessageEventDefinition.class::isInstance)
                        .map(MessageEventDefinition.class::cast)
                        .anyMatch(message -> "messageRequestStillPhotoReshoot".equals(message.getMessageRef())),
                "补拍边界事件必须引用补拍消息");
    }

    private static boolean hasTerminateMessageStart(EventSubProcess subProcess) {
        return subProcess.getFlowElements().stream()
                .filter(StartEvent.class::isInstance)
                .map(StartEvent.class::cast)
                .anyMatch(start -> start.isInterrupting()
                        && start.getEventDefinitions().stream()
                                .filter(MessageEventDefinition.class::isInstance)
                                .map(MessageEventDefinition.class::cast)
                                .anyMatch(message -> "messageTerminateProcess".equals(message.getMessageRef())));
    }

    private static List<String> outgoingTargets(FlowElement element) {
        return ((org.flowable.bpmn.model.FlowNode) element).getOutgoingFlows().stream()
                .map(SequenceFlow::getTargetRef)
                .collect(Collectors.toList());
    }

    private static List<String> incomingSources(FlowElement element) {
        return ((org.flowable.bpmn.model.FlowNode) element).getIncomingFlows().stream()
                .map(SequenceFlow::getSourceRef)
                .collect(Collectors.toList());
    }

    private static Path findProductionBpmn() {
        Path current = Path.of("").toAbsolutePath();
        for (int depth = 0; depth < 6 && current != null; depth++, current = current.getParent()) {
            Path candidate = current.resolve("流程").resolve("apparel-product-launch.bpmn20.xml");
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("未找到生产 BPMN：流程/apparel-product-launch.bpmn20.xml");
    }
}
