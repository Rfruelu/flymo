package cn.iocoder.flymo.module.flymoo.framework.flowable;

import org.flowable.common.engine.impl.util.DefaultClockImpl;
import org.flowable.engine.ManagementService;
import org.flowable.engine.ProcessEngine;
import org.flowable.engine.ProcessEngineConfiguration;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.engine.repository.Deployment;
import org.flowable.engine.repository.ProcessDefinition;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.eventsubscription.api.EventSubscription;
import org.flowable.job.api.Job;
import org.flowable.task.api.Task;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProductionBpmnFlowableTest {

    private static final String PROCESS_KEY = "flymooApparelProductLaunch";
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 29, 10, 0);
    private static final AtomicInteger PROCESS_SEQUENCE = new AtomicInteger();

    private static ProcessEngine processEngine;
    private static RepositoryService repositoryService;
    private static RuntimeService runtimeService;
    private static TaskService taskService;
    private static ManagementService managementService;
    private static DefaultClockImpl clock;
    private static String productionDefinitionId;

    @BeforeAll
    static void startEngine() throws Exception {
        clock = new DefaultClockImpl(TimeZone.getDefault());
        clock.setCurrentTime(Date.from(NOW.atZone(TimeZone.getDefault().toZoneId()).toInstant()));
        ProcessEngineConfiguration configuration = ProcessEngineConfiguration
                .createStandaloneInMemProcessEngineConfiguration()
                .setJdbcUrl("jdbc:h2:mem:production-bpmn-flowable;DB_CLOSE_DELAY=-1")
                .setJdbcDriver("org.h2.Driver")
                .setJdbcUsername("sa")
                .setJdbcPassword("")
                .setDatabaseSchemaUpdate(ProcessEngineConfiguration.DB_SCHEMA_UPDATE_TRUE)
                .setAsyncExecutorActivate(false)
                .setClock(clock);
        processEngine = configuration.buildProcessEngine();
        repositoryService = processEngine.getRepositoryService();
        runtimeService = processEngine.getRuntimeService();
        taskService = processEngine.getTaskService();
        managementService = processEngine.getManagementService();

        Path bpmnPath = findProductionBpmn();
        Deployment deployment = repositoryService.createDeployment()
                .addInputStream(bpmnPath.getFileName().toString(), Files.newInputStream(bpmnPath))
                .deploy();
        productionDefinitionId = repositoryService.createProcessDefinitionQuery()
                .deploymentId(deployment.getId()).singleResult().getId();
    }

    @AfterAll
    static void stopEngine() {
        if (processEngine != null) {
            processEngine.close();
        }
        if (clock != null) {
            clock.reset();
        }
    }

    @BeforeEach
    void resetClock() {
        clock.setCurrentTime(Date.from(NOW.atZone(TimeZone.getDefault().toZoneId()).toInstant()));
    }

    @Test
    void b1StylingPlanOutputWaitsForCopyAndStillImageRetouch() {
        String processInstanceId = startProcess(NOW.minusMinutes(1));
        complete(processInstanceId, "sampleDelivery", "sampleDeliveryDecision", "APPROVE");
        complete(processInstanceId, "confirmSample", "confirmSampleDecision", "APPROVE");
        complete(processInstanceId, "stillPhoto", "stillPhotoDecision", "APPROVE");

        assertNull(task(processInstanceId, "stylingPlanOutput"));
        taskService.complete(task(processInstanceId, "copyOutput").getId(), Map.of());
        complete(processInstanceId, "copyReview", "copyReviewDecision", "APPROVE");
        assertNull(task(processInstanceId, "stylingPlanOutput"));

        complete(processInstanceId, "stillImageRetouchAssign", "stillImageRetouchAssignDecision", "APPROVE");
        complete(processInstanceId, "stillImageRetouch", "stillImageRetouchDecision", "APPROVE");
        complete(processInstanceId, "stillImageRetouchReview", "stillImageRetouchReviewDecision", "APPROVE");

        assertNotNull(task(processInstanceId, "stylingPlanOutput"));
    }

    @Test
    void b2ReshootMessageCancelsFirstImageGenerationAndStartsReshoot() {
        String processInstanceId = atImageGeneration();
        Task generation = task(processInstanceId, "imageGeneration");

        correlateMessage("FLYMOO_REQUEST_STILL_PHOTO_RESHOOT", processInstanceId);

        assertNull(taskService.createTaskQuery().taskId(generation.getId()).singleResult());
        Task reshoot = task(processInstanceId, "stillPhotoReshoot");
        assertEquals("stillPhotoReshoot", reshoot.getTaskDefinitionKey());
    }

    @Test
    void b3TerminateMessageEndsProcessWithoutDeleteCall() {
        String processInstanceId = startProcess(NOW.minusMinutes(1));

        correlateMessage("FLYMOO_TERMINATE_PROCESS", processInstanceId);

        assertNull(runtimeService.createProcessInstanceQuery().processInstanceId(processInstanceId).singleResult());
        assertTrue(taskService.createTaskQuery().processInstanceId(processInstanceId).list().isEmpty());
    }

    @Test
    void b4SecondReviewReturnDecisionRecreatesPostL1Generation() {
        String processInstanceId = atImageReviewL2();
        String reviewTaskId = task(processInstanceId, "imageReviewL2").getId();

        taskService.complete(reviewTaskId,
                Map.of("imageReviewL2Decision", "RETURN_IMAGE_GENERATION"));

        Task generation = task(processInstanceId, "imageGenerationAfterL1");
        assertNotNull(generation);
        assertNull(taskService.createTaskQuery().taskId(reviewTaskId).singleResult());
    }

    @Test
    void b5SampleDeliveryWaitsForConfiguredTimer() {
        String processInstanceId = startProcess(NOW.plusHours(1));

        assertNotNull(runtimeService.createProcessInstanceQuery().processInstanceId(processInstanceId).singleResult());
        assertNull(task(processInstanceId, "sampleDelivery"));
        Job timerJob = managementService.createTimerJobQuery().processInstanceId(processInstanceId).singleResult();
        assertNotNull(timerJob);

        clock.setCurrentTime(Date.from(NOW.plusHours(2).atZone(TimeZone.getDefault().toZoneId()).toInstant()));
        Job executableJob = managementService.moveTimerToExecutableJob(timerJob.getId());
        managementService.executeJob(executableJob.getId());

        assertNotNull(task(processInstanceId, "sampleDelivery"));
    }

    @Test
    void b2ReshootMessageAlsoCancelsPostL1GenerationAndReturnsToIt() {
        String processInstanceId = atImageGenerationAfterL1();
        Task generation = task(processInstanceId, "imageGenerationAfterL1");

        correlateMessage("FLYMOO_REQUEST_STILL_PHOTO_RESHOOT", processInstanceId);

        assertNull(taskService.createTaskQuery().taskId(generation.getId()).singleResult());
        assertNotNull(task(processInstanceId, "stillPhotoReshoot"));

        taskService.complete(task(processInstanceId, "stillPhotoReshoot").getId(), Map.of());

        assertNotNull(task(processInstanceId, "imageGenerationAfterL1"));
        assertNull(task(processInstanceId, "imageGeneration"));
        assertNull(runtimeService.getVariable(processInstanceId, "stillPhotoReshootReturnNode"));
    }

    @Test
    void manualBranchMessageStartsNonInterruptingBranchOnceAndCompletesIndependently() {
        String processInstanceId = startProcess(NOW.minusMinutes(1));
        Map<String, Object> manualVariables = new HashMap<>();
        manualVariables.put("manualPageProductionAssignAssignee", "1");
        manualVariables.put("manualPageProductionAssignee", "1");
        manualVariables.put("manualPageLaunchAssignAssignee", "1");
        manualVariables.put("manualPageReviewerIds", List.of(1L));
        manualVariables.put("manualLaunchTargets", List.of(Map.of(
                "platformCode", "TAOBAO",
                "assignee", "1",
                "deadline", NOW.plusDays(1))));
        manualVariables.put("manualProductLaunchAssigneeIds", List.of(1L));
        runtimeService.setVariables(processInstanceId, manualVariables);
        Task mainTask = task(processInstanceId, "sampleDelivery");

        correlateMessage("FLYMOO_START_MANUAL_PAGE_BRANCH", processInstanceId);

        assertNotNull(taskService.createTaskQuery().taskId(mainTask.getId()).singleResult());
        assertNotNull(task(processInstanceId, "manualPageProductionAssign"));
        assertEquals(Boolean.TRUE, runtimeService.getVariable(processInstanceId, "manualPageBranchStarted"));
        assertEquals(2, taskService.createTaskQuery().processInstanceId(processInstanceId).count());

        taskService.complete(task(processInstanceId, "manualPageProductionAssign").getId(), Map.of());
        complete(processInstanceId, "manualPageProduction", "manualPageProductionDecision", "APPROVE");
        runtimeService.setVariable(processInstanceId, "manualPageReviewAllApproved", true);
        taskService.complete(task(processInstanceId, "manualPageReview").getId(), Map.of());
        complete(processInstanceId, "manualPageLaunchAssign", "manualPageLaunchAssignDecision", "APPROVE");
        runtimeService.setVariable(processInstanceId, "videoReviewApproved", true);
        runtimeService.setVariable(processInstanceId, "manualProductLaunchAllApproved", true);
        taskService.complete(task(processInstanceId, "manualProductLaunch").getId(), Map.of());

        assertNull(task(processInstanceId, "manualProductLaunch"));
        assertNotNull(taskService.createTaskQuery().taskId(mainTask.getId()).singleResult());
        assertEquals(1, taskService.createTaskQuery().processInstanceId(processInstanceId).count());
        assertNotNull(runtimeService.createProcessInstanceQuery().processInstanceId(processInstanceId).singleResult());
    }

    @Test
    void reworkRouteCopyRunsCopyChainOnlyAndClearsReworkState() {
        String processInstanceId = atPageProduction();
        complete(processInstanceId, "pageProduction", "pageProductionDecision", "RETURN_STYLING_PLAN_OUTPUT");
        assertEquals(Boolean.TRUE, runtimeService.getVariable(processInstanceId, "pageReworkMode"));

        complete(processInstanceId, "stylingPlanOutput", "pageReworkRoute", "COPY");

        assertNotNull(task(processInstanceId, "copyOutput"));
        assertNull(task(processInstanceId, "stillImageRetouchAssign"));
        assertNull(task(processInstanceId, "stylingPlanReview"));
        taskService.complete(task(processInstanceId, "copyOutput").getId(), Map.of());
        complete(processInstanceId, "copyReview", "copyReviewDecision", "APPROVE");

        assertNotNull(task(processInstanceId, "pageProductionAssign"));
        assertEquals(Boolean.FALSE, runtimeService.getVariable(processInstanceId, "pageReworkMode"));
        assertEquals("", runtimeService.getVariable(processInstanceId, "pageReworkRoute"));
    }

    @Test
    void reworkRouteStillImageRetouchRunsStillImageChainOnlyAndClearsReworkState() {
        String processInstanceId = atPageProduction();
        complete(processInstanceId, "pageProduction", "pageProductionDecision", "RETURN_STYLING_PLAN_OUTPUT");

        complete(processInstanceId, "stylingPlanOutput", "pageReworkRoute", "STILL_IMAGE_RETOUCH");

        assertNotNull(task(processInstanceId, "stillImageRetouchAssign"));
        assertNull(task(processInstanceId, "copyOutput"));
        assertNull(task(processInstanceId, "stylingPlanReview"));
        complete(processInstanceId, "stillImageRetouchAssign", "stillImageRetouchAssignDecision", "APPROVE");
        complete(processInstanceId, "stillImageRetouch", "stillImageRetouchDecision", "APPROVE");
        complete(processInstanceId, "stillImageRetouchReview", "stillImageRetouchReviewDecision", "APPROVE");

        assertNotNull(task(processInstanceId, "pageProductionAssign"));
        assertEquals(Boolean.FALSE, runtimeService.getVariable(processInstanceId, "pageReworkMode"));
        assertEquals("", runtimeService.getVariable(processInstanceId, "pageReworkRoute"));
    }

    @Test
    void reworkRouteStylingPlanReviewRunsImageAndRetouchChainsAndClearsReworkState() {
        String processInstanceId = atPageProduction();
        complete(processInstanceId, "pageProduction", "pageProductionDecision", "RETURN_STYLING_PLAN_OUTPUT");

        complete(processInstanceId, "stylingPlanOutput", "pageReworkRoute", "STYLING_PLAN_REVIEW");

        assertNotNull(task(processInstanceId, "stylingPlanReview"));
        assertNull(task(processInstanceId, "copyOutput"));
        assertNull(task(processInstanceId, "stillImageRetouchAssign"));
        complete(processInstanceId, "stylingPlanReview", "stylingPlanReviewAllApproved", true);
        complete(processInstanceId, "imageGenerationAssign", "imageGenerationAssignDecision", "APPROVE");
        complete(processInstanceId, "imageGeneration", "imageGenerationDecision", "APPROVE");
        complete(processInstanceId, "imageReviewL1", "imageReviewL1Decision", "APPROVE");
        complete(processInstanceId, "imageGenerationAfterL1", "imageGenerationAfterL1Decision", "APPROVE");
        complete(processInstanceId, "imageReviewL2", "imageReviewL2Decision", "APPROVE");
        complete(processInstanceId, "retouchAssign", "retouchAssignDecision", "APPROVE");
        complete(processInstanceId, "retouch", "retouchDecision", "APPROVE");
        complete(processInstanceId, "retouchReview", "retouchReviewDecision", "APPROVE");

        assertNotNull(task(processInstanceId, "pageProductionAssign"));
        assertEquals(Boolean.FALSE, runtimeService.getVariable(processInstanceId, "pageReworkMode"));
        assertEquals("", runtimeService.getVariable(processInstanceId, "pageReworkRoute"));
    }

    @Test
    void reworkRouteStillPhotoReturnsToShootingSkipsVideoScriptAndRebuildsPageChain() {
        String processInstanceId = atPageProduction();
        complete(processInstanceId, "pageProduction", "pageProductionDecision", "RETURN_STYLING_PLAN_OUTPUT");

        complete(processInstanceId, "stylingPlanOutput", "pageReworkRoute", "STILL_PHOTO");

        assertNotNull(task(processInstanceId, "stillPhoto"));
        assertEquals("STILL_PHOTO_RUNNING", runtimeService.getVariable(processInstanceId, "pageReworkRoute"));
        complete(processInstanceId, "stillPhoto", "stillPhotoDecision", "APPROVE");
        assertNull(task(processInstanceId, "videoScriptProduction"));
        taskService.complete(task(processInstanceId, "copyOutput").getId(), Map.of());
        complete(processInstanceId, "copyReview", "copyReviewDecision", "APPROVE");
        complete(processInstanceId, "stillImageRetouchAssign", "stillImageRetouchAssignDecision", "APPROVE");
        complete(processInstanceId, "stillImageRetouch", "stillImageRetouchDecision", "APPROVE");
        complete(processInstanceId, "stillImageRetouchReview", "stillImageRetouchReviewDecision", "APPROVE");
        taskService.complete(task(processInstanceId, "stylingPlanOutput").getId(), Map.of());
        complete(processInstanceId, "stylingPlanReview", "stylingPlanReviewAllApproved", true);
        complete(processInstanceId, "imageGenerationAssign", "imageGenerationAssignDecision", "APPROVE");
        complete(processInstanceId, "imageGeneration", "imageGenerationDecision", "APPROVE");
        complete(processInstanceId, "imageReviewL1", "imageReviewL1Decision", "APPROVE");
        complete(processInstanceId, "imageGenerationAfterL1", "imageGenerationAfterL1Decision", "APPROVE");
        complete(processInstanceId, "imageReviewL2", "imageReviewL2Decision", "APPROVE");
        complete(processInstanceId, "retouchAssign", "retouchAssignDecision", "APPROVE");
        complete(processInstanceId, "retouch", "retouchDecision", "APPROVE");
        complete(processInstanceId, "retouchReview", "retouchReviewDecision", "APPROVE");

        assertNotNull(task(processInstanceId, "pageProductionAssign"));
        assertEquals(Boolean.FALSE, runtimeService.getVariable(processInstanceId, "pageReworkMode"));
        assertEquals("", runtimeService.getVariable(processInstanceId, "pageReworkRoute"));
    }

    @Test
    void newInstancesBindToLatestDefinitionWhileRunningInstanceKeepsOriginal() {
        String oldProcessInstanceId = startProcess(NOW.minusMinutes(1));
        ProcessInstance oldInstance = runtimeService.createProcessInstanceQuery()
                .processInstanceId(oldProcessInstanceId).singleResult();
        assertEquals(productionDefinitionId, oldInstance.getProcessDefinitionId());

        String probeBpmn = """
                <?xml version="1.0" encoding="UTF-8"?>
                <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                             xmlns:flowable="http://flowable.org/bpmn"
                             targetNamespace="https://flymoo.com/process/version-probe">
                  <process id="flymooApparelProductLaunch" name="版本探针" isExecutable="true">
                    <startEvent id="probeStart" />
                    <sequenceFlow id="probeFlow1" sourceRef="probeStart" targetRef="probeUserTask" />
                    <userTask id="probeUserTask" name="版本探针任务" />
                    <sequenceFlow id="probeFlow2" sourceRef="probeUserTask" targetRef="probeEnd" />
                    <endEvent id="probeEnd" />
                  </process>
                </definitions>
                """;
        Deployment probeDeployment = repositoryService.createDeployment()
                .addString("version-probe.bpmn20.xml", probeBpmn).deploy();
        try {
            ProcessDefinition probeDefinition = repositoryService.createProcessDefinitionQuery()
                    .deploymentId(probeDeployment.getId()).singleResult();
            ProcessInstance newInstance = runtimeService.startProcessInstanceByKey(PROCESS_KEY,
                    "version-probe-" + PROCESS_SEQUENCE.incrementAndGet());
            assertEquals(probeDefinition.getId(), newInstance.getProcessDefinitionId());
            assertNotNull(taskService.createTaskQuery().processInstanceId(newInstance.getId())
                    .taskDefinitionKey("probeUserTask").singleResult());
            ProcessInstance stillOld = runtimeService.createProcessInstanceQuery()
                    .processInstanceId(oldProcessInstanceId).singleResult();
            assertEquals(productionDefinitionId, stillOld.getProcessDefinitionId());
        } finally {
            repositoryService.deleteDeployment(probeDeployment.getId(), true);
        }
    }

    private String atImageGeneration() {
        String processInstanceId = b1ReadyForStylingPlanOutput();
        taskService.complete(task(processInstanceId, "stylingPlanOutput").getId(), Map.of());
        taskService.complete(task(processInstanceId, "stylingPlanReview").getId(),
                Map.of("stylingPlanReviewAllApproved", true));
        complete(processInstanceId, "imageGenerationAssign", "imageGenerationAssignDecision", "APPROVE");
        assertNotNull(task(processInstanceId, "imageGeneration"));
        return processInstanceId;
    }

    private String atImageReviewL2() {
        String processInstanceId = atImageGenerationAfterL1();
        complete(processInstanceId, "imageGenerationAfterL1", "imageGenerationAfterL1Decision", "APPROVE");
        assertNotNull(task(processInstanceId, "imageReviewL2"));
        return processInstanceId;
    }

    private String atImageGenerationAfterL1() {
        String processInstanceId = atImageGeneration();
        complete(processInstanceId, "imageGeneration", "imageGenerationDecision", "APPROVE");
        complete(processInstanceId, "imageReviewL1", "imageReviewL1Decision", "APPROVE");
        assertNotNull(task(processInstanceId, "imageGenerationAfterL1"));
        return processInstanceId;
    }

    private String atPageProduction() {
        String processInstanceId = b1ReadyForStylingPlanOutput();
        taskService.complete(task(processInstanceId, "stylingPlanOutput").getId(), Map.of());
        complete(processInstanceId, "stylingPlanReview", "stylingPlanReviewAllApproved", true);
        complete(processInstanceId, "imageGenerationAssign", "imageGenerationAssignDecision", "APPROVE");
        complete(processInstanceId, "imageGeneration", "imageGenerationDecision", "APPROVE");
        complete(processInstanceId, "imageReviewL1", "imageReviewL1Decision", "APPROVE");
        complete(processInstanceId, "imageGenerationAfterL1", "imageGenerationAfterL1Decision", "APPROVE");
        complete(processInstanceId, "imageReviewL2", "imageReviewL2Decision", "APPROVE");
        complete(processInstanceId, "retouchAssign", "retouchAssignDecision", "APPROVE");
        complete(processInstanceId, "retouch", "retouchDecision", "APPROVE");
        complete(processInstanceId, "retouchReview", "retouchReviewDecision", "APPROVE");
        complete(processInstanceId, "pageProductionAssign", "pageProductionAssignDecision", "APPROVE");
        assertNotNull(task(processInstanceId, "pageProduction"));
        return processInstanceId;
    }

    private String b1ReadyForStylingPlanOutput() {
        String processInstanceId = startProcess(NOW.minusMinutes(1));
        complete(processInstanceId, "sampleDelivery", "sampleDeliveryDecision", "APPROVE");
        complete(processInstanceId, "confirmSample", "confirmSampleDecision", "APPROVE");
        complete(processInstanceId, "stillPhoto", "stillPhotoDecision", "APPROVE");
        taskService.complete(task(processInstanceId, "copyOutput").getId(), Map.of());
        complete(processInstanceId, "copyReview", "copyReviewDecision", "APPROVE");
        complete(processInstanceId, "stillImageRetouchAssign", "stillImageRetouchAssignDecision", "APPROVE");
        complete(processInstanceId, "stillImageRetouch", "stillImageRetouchDecision", "APPROVE");
        complete(processInstanceId, "stillImageRetouchReview", "stillImageRetouchReviewDecision", "APPROVE");
        return processInstanceId;
    }

    private String startProcess(LocalDateTime sampleDeliveryStartTime) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("sampleDeliveryStartTime", sampleDeliveryStartTime);
        variables.put("needStillImageColorCorrection", false);
        variables.put("needVideoScriptProduction", false);
        variables.put("stylingPlanReviewerIds", List.of(1L));
        variables.put("pageReviewerIds", List.of(1L));
        variables.put("launchTargets", List.of(Map.of(
                "platformCode", "TAOBAO",
                "assignee", "1",
                "deadline", NOW.plusDays(1))));
        for (String assignee : List.of(
                "sampleDeliveryAssignee", "confirmSampleAssignee", "stillPhotoAssignee",
                "stillImageColorCorrectionAssignAssignee", "stillImageColorCorrectionAssignee",
                "stillImageColorCorrectionReviewAssignee",
                "copyOutputAssignee", "copyReviewAssignee", "stylingPlanOutputAssignee",
                "imageGenerationAssignAssignee", "imageGenerationAssignee", "stillPhotoReshootAssignee",
                "imageReviewL1Assignee", "imageGenerationAfterL1Assignee", "imageReviewL2Assignee",
                "retouchAssignAssignee", "retouchAssignee", "retouchReviewAssignee",
                "videoScriptProductionAssignee", "videoScriptReviewAssignee",
                "videoProductionAssignee", "videoReviewAssignee",
                "stillImageRetouchAssignAssignee", "stillImageRetouchAssignee", "stillImageRetouchReviewAssignee",
                "pageProductionAssignAssignee", "pageProductionAssignee", "pageLaunchAssignAssignee")) {
            variables.put(assignee, "1");
        }
        String processInstanceId = runtimeService.startProcessInstanceById(productionDefinitionId,
                "production-bpmn-" + PROCESS_SEQUENCE.incrementAndGet(), variables).getId();
        if (!sampleDeliveryStartTime.isAfter(NOW)) {
            Job timerJob = managementService.createTimerJobQuery().processInstanceId(processInstanceId).singleResult();
            assertNotNull(timerJob);
            Job executableJob = managementService.moveTimerToExecutableJob(timerJob.getId());
            managementService.executeJob(executableJob.getId());
        }
        return processInstanceId;
    }

    private void complete(String processInstanceId, String taskDefinitionKey, String variable, Object value) {
        Task task = task(processInstanceId, taskDefinitionKey);
        taskService.complete(task.getId(), Map.of(variable, value));
    }

    private Task task(String processInstanceId, String taskDefinitionKey) {
        return taskService.createTaskQuery().processInstanceId(processInstanceId)
                .taskDefinitionKey(taskDefinitionKey).singleResult();
    }

    private void correlateMessage(String messageName, String processInstanceId) {
        EventSubscription subscription = runtimeService.createEventSubscriptionQuery()
                .processInstanceId(processInstanceId).eventName(messageName).singleResult();
        assertNotNull(subscription, "生产 BPMN 必须注册消息 " + messageName);
        runtimeService.messageEventReceived(messageName, subscription.getExecutionId());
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
