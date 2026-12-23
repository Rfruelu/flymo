package cn.iocoder.flymo.module.flymoo.service.task;

import cn.iocoder.flymo.framework.common.enums.CommonStatusEnum;
import cn.iocoder.flymo.framework.common.exception.ServiceException;
import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.flymo.module.bpm.dal.dataobject.definition.BpmFormDO;
import cn.iocoder.flymo.module.bpm.service.definition.BpmFormService;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.CompleteTaskReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.LaunchTaskDetailRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.LaunchTaskPageReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.LaunchTaskRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.NodeOutputItemDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.process.LaunchProcessDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchNodeOutputDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchNodePlanDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchPlatformReviewDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchTaskRecordDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.process.LaunchProcessMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchNodeOutputMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchNodePlanMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchPlatformReviewMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchTaskRecordMapper;
import cn.iocoder.flymo.module.flymoo.enums.LaunchProcessStatusEnum;
import cn.iocoder.flymo.module.flymoo.enums.NodeCodeConstants;
import cn.iocoder.flymo.module.flymoo.enums.NodeDecisionConstants;
import cn.iocoder.flymo.module.flymoo.service.style.LaunchStyleService;
import cn.iocoder.flymo.module.flymoo.service.task.handler.NodeHandler;
import cn.iocoder.flymo.module.flymoo.service.task.handler.NodeHandlerFactory;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.task.api.Task;
import org.flowable.task.api.TaskQuery;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;

import java.time.LocalDateTime;
import java.util.Date;
import java.util.List;
import java.util.Map;

import static cn.iocoder.flymo.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * {@link LaunchTaskServiceImpl} 的单元测试
 */
public class LaunchTaskServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private LaunchTaskServiceImpl taskService;

    @Mock
    private TaskService flowableTaskService;
    @Mock
    private RuntimeService runtimeService;
    @Mock
    private RedissonClient redissonClient;
    @Mock
    private NodeHandlerFactory nodeHandlerFactory;
    @Mock
    private LaunchTaskTxService txService;
    @Mock
    private LaunchRequirementService requirementService;
    @Mock
    private LaunchProcessMapper processMapper;
    @Mock
    private LaunchStyleService styleService;
    @Mock
    private LaunchTaskRecordMapper recordMapper;
    @Mock
    private LaunchNodeOutputMapper nodeOutputMapper;
    @Mock
    private LaunchNodePlanMapper nodePlanMapper;
    @Mock
    private LaunchPlatformReviewMapper platformReviewMapper;
    @Mock
    private BpmFormService formService;

    @Mock
    private RLock lock;
    @Mock
    private TaskQuery taskQuery;
    @Mock
    private Task task;
    @Mock
    private NodeHandler nodeHandler;

    private CompleteTaskReqDTO buildCompleteReq() {
        CompleteTaskReqDTO req = new CompleteTaskReqDTO();
        req.setTaskId("task-1");
        req.setDecision(NodeDecisionConstants.APPROVE);
        req.setComment("同意");
        return req;
    }

    private void mockLock() {
        when(redissonClient.getLock("flymoo:task:complete:task-1")).thenReturn(lock);
        lenient().when(lock.isHeldByCurrentThread()).thenReturn(true);
    }

    private void mockTaskQuery() {
        when(flowableTaskService.createTaskQuery()).thenReturn(taskQuery);
        when(taskQuery.taskId("task-1")).thenReturn(taskQuery);
        lenient().when(taskQuery.processDefinitionKey(anyString())).thenReturn(taskQuery);
    }

    // ========== completeTask ==========

    @Test
    public void testCompleteTask_lockFail() {
        mockLock();
        when(lock.tryLock()).thenReturn(false);

        assertServiceException(() -> taskService.completeTask(1L, buildCompleteReq()), TASK_PROCESSING);

        verify(flowableTaskService, never()).createTaskQuery();
    }

    @Test
    public void testCompleteTask_taskAlreadyCompleted() {
        mockLock();
        when(lock.tryLock()).thenReturn(true);
        mockTaskQuery();
        when(taskQuery.singleResult()).thenReturn(null);

        assertServiceException(() -> taskService.completeTask(1L, buildCompleteReq()), TASK_ALREADY_COMPLETED);

        verify(lock).unlock();
    }

    @Test
    public void testCompleteTask_assignedToOtherUser_rejected() {
        mockLock();
        when(lock.tryLock()).thenReturn(true);
        mockTaskQuery();
        when(taskQuery.singleResult()).thenReturn(task);
        when(task.getAssignee()).thenReturn("2");

        assertServiceException(() -> taskService.completeTask(1L, buildCompleteReq()), TASK_NO_PERMISSION);

        verify(nodeHandlerFactory, never()).get(anyString());
        verify(txService, never()).doComplete(any(), any(), any(), any(), any());
        verify(lock).unlock();
    }

    @Test
    public void testCompleteTask_requirementFieldInvalid_blocksComplete() {
        mockLock();
        when(lock.tryLock()).thenReturn(true);
        mockTaskQuery();
        when(taskQuery.singleResult()).thenReturn(task);
        when(task.getFormKey()).thenReturn(NodeCodeConstants.STYLING_PLAN_OUTPUT);
        when(task.getProcessInstanceId()).thenReturn("pi-1");
        when(runtimeService.getVariable("pi-1", NodeCodeConstants.VAR_PROCESS_ID)).thenReturn(100L);
        when(nodeHandlerFactory.get(NodeCodeConstants.STYLING_PLAN_OUTPUT)).thenReturn(nodeHandler);
        CompleteTaskReqDTO req = buildCompleteReq();
        req.setFormData(Map.of("colorList", "红".repeat(2001)));
        doThrow(cn.iocoder.flymo.framework.common.exception.util.ServiceExceptionUtil.exception(
                REQUIREMENT_FIELD_INVALID, "colorList 不能超过 2000 字"))
                .when(requirementService).validateFormData(req.getFormData());

        assertServiceException(() -> taskService.completeTask(1L, req),
                REQUIREMENT_FIELD_INVALID, "colorList 不能超过 2000 字");

        verify(txService, never()).doComplete(anyLong(), anyLong(), any(), any(), any());
        verify(lock).unlock();
    }

    @Test
    public void testGetRequirementVariables_delegates() {
        when(requirementService.getPromptVariables(100L)).thenReturn(Map.of("color_list", "红色"));

        assertEquals(Map.of("color_list", "红色"), taskService.getRequirementVariables(100L));
    }

    @Test
    public void testCompleteTask_success() {
        mockLock();
        when(lock.tryLock()).thenReturn(true);
        mockTaskQuery();
        when(taskQuery.singleResult()).thenReturn(task);
        when(task.getFormKey()).thenReturn(NodeCodeConstants.SAMPLE_DELIVERY);
        when(task.getProcessInstanceId()).thenReturn("pi-1");
        when(runtimeService.getVariable("pi-1", NodeCodeConstants.VAR_PROCESS_ID)).thenReturn(100L);
        when(nodeHandlerFactory.get(NodeCodeConstants.SAMPLE_DELIVERY)).thenReturn(nodeHandler);
        CompleteTaskReqDTO req = buildCompleteReq();

        taskService.completeTask(1L, req);

        verify(nodeHandler).validate(1L, task, req);
        verify(requirementService).validateFormData(req.getFormData());
        verify(txService).doComplete(1L, 100L, task, nodeHandler, req);
        verify(lock).unlock();
    }

    @Test
    public void testCompleteTask_validateFails_unlock() {
        mockLock();
        when(lock.tryLock()).thenReturn(true);
        mockTaskQuery();
        when(taskQuery.singleResult()).thenReturn(task);
        when(task.getFormKey()).thenReturn(NodeCodeConstants.SAMPLE_DELIVERY);
        when(task.getProcessInstanceId()).thenReturn("pi-1");
        when(runtimeService.getVariable("pi-1", NodeCodeConstants.VAR_PROCESS_ID)).thenReturn(100L);
        when(nodeHandlerFactory.get(NodeCodeConstants.SAMPLE_DELIVERY)).thenReturn(nodeHandler);
        CompleteTaskReqDTO req = buildCompleteReq();
        doThrow(new ServiceException(TASK_DECISION_INVALID)).when(nodeHandler).validate(1L, task, req);

        assertServiceException(() -> taskService.completeTask(1L, req), TASK_DECISION_INVALID);

        verify(txService, never()).doComplete(any(), any(), any(), any(), any());
        verify(lock).unlock();
    }

    // ========== getTaskDetail ==========

    @Test
    public void testGetTaskDetail_taskNotExists() {
        mockTaskQuery();
        when(taskQuery.singleResult()).thenReturn(null);

        assertServiceException(() -> taskService.getTaskDetail(1L, "task-1"), TASK_NOT_EXISTS);
    }

    @Test
    public void testGetTaskDetail_assignedToOtherUser_rejected() {
        mockTaskQuery();
        when(taskQuery.singleResult()).thenReturn(task);
        when(task.getAssignee()).thenReturn("2");

        assertServiceException(() -> taskService.getTaskDetail(1L, "task-1"), TASK_NO_PERMISSION);

        verify(nodeHandlerFactory, never()).get(anyString());
    }

    @Test
    public void testGetTaskDetail_success() {
        mockTaskQuery();
        when(taskQuery.singleResult()).thenReturn(task);
        when(task.getFormKey()).thenReturn(NodeCodeConstants.SAMPLE_DELIVERY);
        when(task.getProcessInstanceId()).thenReturn("pi-1");
        when(runtimeService.getVariable("pi-1", NodeCodeConstants.VAR_PROCESS_ID)).thenReturn(100L);
        when(nodeHandlerFactory.get(NodeCodeConstants.SAMPLE_DELIVERY)).thenReturn(nodeHandler);
        when(nodeHandler.allowedDecisions(task)).thenReturn(List.of(NodeDecisionConstants.APPROVE));
        when(styleService.listByProcessId(100L)).thenReturn(List.of());
        LaunchTaskRecordDO record = LaunchTaskRecordDO.builder()
                .formData(Map.of("remark", "首次提交")).build();
        when(recordMapper.selectLatestByProcessIdAndNodeCode(100L, NodeCodeConstants.SAMPLE_DELIVERY))
                .thenReturn(record);
        LaunchNodeOutputDO output = LaunchNodeOutputDO.builder()
                .styleId(0L).outputCode("images").dataType("ImageAsset[]")
                .content(List.of(Map.of("url", "http://oss/a.png"))).build();
        when(nodeOutputMapper.selectListByProcessAndNode(100L, NodeCodeConstants.SAMPLE_DELIVERY))
                .thenReturn(List.of(output));

        LaunchTaskDetailRespDTO detail = taskService.getTaskDetail(1L, "task-1");

        assertEquals("task-1", detail.getTaskId());
        assertEquals(100L, detail.getProcessId());
        assertEquals(NodeCodeConstants.SAMPLE_DELIVERY, detail.getNodeCode());
        assertNull(detail.getFormId());
        assertEquals(List.of(NodeDecisionConstants.APPROVE), detail.getAllowedDecisions());
        assertEquals(false, detail.getFrozen());
        assertEquals("MAIN", detail.getBranchType());
        assertNotNull(detail.getStyles());
        assertEquals(Map.of("remark", "首次提交"), detail.getFormData());
        assertEquals(1, detail.getOutputs().size());
        NodeOutputItemDTO echo = detail.getOutputs().get(0);
        assertEquals(0L, echo.getStyleId());
        assertEquals("images", echo.getOutputCode());
        assertEquals("ImageAsset[]", echo.getDataType());
        assertEquals(List.of(Map.of("url", "http://oss/a.png")), echo.getContent());
    }

    // ========== getTaskDetail：nodeCode → formId 绑定（016） ==========

    private void mockDetailTaskBasics() {
        mockTaskQuery();
        when(taskQuery.singleResult()).thenReturn(task);
        when(task.getFormKey()).thenReturn(NodeCodeConstants.SAMPLE_DELIVERY);
        when(task.getProcessInstanceId()).thenReturn("pi-1");
        when(runtimeService.getVariable("pi-1", NodeCodeConstants.VAR_PROCESS_ID)).thenReturn(100L);
        when(nodeHandlerFactory.get(NodeCodeConstants.SAMPLE_DELIVERY)).thenReturn(nodeHandler);
        when(nodeHandler.allowedDecisions(task)).thenReturn(List.of(NodeDecisionConstants.APPROVE));
        when(styleService.listByProcessId(100L)).thenReturn(List.of());
    }

    private BpmFormDO buildForm(Long id, String name, Integer status) {
        return BpmFormDO.builder().id(id).name(name).status(status).build();
    }

    @Test
    public void testGetTaskDetail_formIdResolvedByNodeCode() {
        mockDetailTaskBasics();
        when(formService.getFormList()).thenReturn(List.of(
                buildForm(11L, "OTHER_NODE", CommonStatusEnum.ENABLE.getStatus()),
                buildForm(22L, NodeCodeConstants.SAMPLE_DELIVERY, CommonStatusEnum.ENABLE.getStatus())));

        LaunchTaskDetailRespDTO detail = taskService.getTaskDetail(1L, "task-1");

        assertEquals(22L, detail.getFormId());
    }

    @Test
    public void testGetTaskDetail_formIdNullWhenNoForm() {
        mockDetailTaskBasics();
        when(formService.getFormList()).thenReturn(List.of());

        LaunchTaskDetailRespDTO detail = taskService.getTaskDetail(1L, "task-1");

        assertNull(detail.getFormId());
    }

    @Test
    public void testGetTaskDetail_formIdNullWhenDisabled() {
        mockDetailTaskBasics();
        when(formService.getFormList()).thenReturn(List.of(
                buildForm(22L, NodeCodeConstants.SAMPLE_DELIVERY, CommonStatusEnum.DISABLE.getStatus())));

        LaunchTaskDetailRespDTO detail = taskService.getTaskDetail(1L, "task-1");

        assertNull(detail.getFormId());
    }

    @Test
    public void testGetTaskDetail_formIdNullWhenNameMismatch() {
        mockDetailTaskBasics();
        when(formService.getFormList()).thenReturn(List.of(
                buildForm(33L, "SOME_OTHER_FORM", CommonStatusEnum.ENABLE.getStatus())));

        LaunchTaskDetailRespDTO detail = taskService.getTaskDetail(1L, "task-1");

        assertNull(detail.getFormId());
    }

    @Test
    public void testGetTaskDetail_noSavedData() {
        mockTaskQuery();
        when(taskQuery.singleResult()).thenReturn(task);
        when(task.getFormKey()).thenReturn(NodeCodeConstants.SAMPLE_DELIVERY);
        when(task.getProcessInstanceId()).thenReturn("pi-1");
        when(runtimeService.getVariable("pi-1", NodeCodeConstants.VAR_PROCESS_ID)).thenReturn(100L);
        when(nodeHandlerFactory.get(NodeCodeConstants.SAMPLE_DELIVERY)).thenReturn(nodeHandler);
        when(nodeHandler.allowedDecisions(task)).thenReturn(List.of(NodeDecisionConstants.APPROVE));
        when(styleService.listByProcessId(100L)).thenReturn(List.of());

        LaunchTaskDetailRespDTO detail = taskService.getTaskDetail(1L, "task-1");

        assertNotNull(detail.getFormData());
        assertTrue(detail.getFormData().isEmpty());
        assertNotNull(detail.getOutputs());
        assertTrue(detail.getOutputs().isEmpty());
    }

    @Test
    public void testGetTaskDetail_launchNodeFrozenUntilVideoApproved() {
        mockTaskQuery();
        when(taskQuery.singleResult()).thenReturn(task);
        when(task.getFormKey()).thenReturn(NodeCodeConstants.PRODUCT_LAUNCH);
        when(task.getProcessInstanceId()).thenReturn("pi-1");
        when(runtimeService.getVariable("pi-1", NodeCodeConstants.VAR_PROCESS_ID)).thenReturn(100L);
        when(nodeHandlerFactory.get(NodeCodeConstants.PRODUCT_LAUNCH)).thenReturn(nodeHandler);
        when(nodeHandler.allowedDecisions(task)).thenReturn(
                List.of(NodeDecisionConstants.APPROVE, NodeDecisionConstants.RETURN));
        when(styleService.listByProcessId(100L)).thenReturn(List.of());
        when(platformReviewMapper.selectByProcessAndBranch(100L, "MAIN")).thenReturn(List.of(
                LaunchPlatformReviewDO.builder().platformCode("TAOBAO").decision("").build()));
        mockActiveVideoTasks(List.of(videoTask(NodeCodeConstants.VIDEO_PRODUCTION, "video-production-1"),
                videoTask(NodeCodeConstants.VIDEO_REVIEW, "video-review-1")));

        // 视频未审：冻结实时计算，不落库
        when(runtimeService.getVariable("pi-1", "videoReviewApproved")).thenReturn(null);
        LaunchTaskDetailRespDTO frozen = taskService.getTaskDetail(1L, "task-1");
        assertEquals(true, frozen.getFrozen());
        assertEquals("RETURN_TO_ACTIVE_VIDEO_TASK", frozen.getWaitingAction());
        assertEquals("video-review-1", frozen.getWaitingActionTaskId());
        assertEquals(NodeCodeConstants.VIDEO_REVIEW, frozen.getWaitingActionNodeCode());
        assertEquals("MAIN", frozen.getBranchType());
        assertEquals(1, frozen.getPlatforms().size());
        assertEquals("TAOBAO", frozen.getPlatforms().get(0).getPlatformCode());

        // 视频通过：同一任务详情即时解锁
        when(runtimeService.getVariable("pi-1", "videoReviewApproved")).thenReturn(true);
        LaunchTaskDetailRespDTO unlocked = taskService.getTaskDetail(1L, "task-1");
        assertEquals(false, unlocked.getFrozen());
        assertNull(unlocked.getWaitingAction());
        assertNull(unlocked.getWaitingActionTaskId());
        assertNull(unlocked.getWaitingActionNodeCode());
    }

    @Test
    public void testGetTaskDetail_frozenWithoutActiveVideoTaskReturnsNullTarget() {
        mockTaskQuery();
        when(taskQuery.singleResult()).thenReturn(task);
        when(task.getFormKey()).thenReturn(NodeCodeConstants.PRODUCT_LAUNCH);
        when(task.getProcessInstanceId()).thenReturn("pi-1");
        when(runtimeService.getVariable("pi-1", NodeCodeConstants.VAR_PROCESS_ID)).thenReturn(100L);
        when(runtimeService.getVariable("pi-1", "videoReviewApproved")).thenReturn(null);
        when(nodeHandlerFactory.get(NodeCodeConstants.PRODUCT_LAUNCH)).thenReturn(nodeHandler);
        when(nodeHandler.allowedDecisions(task)).thenReturn(List.of(NodeDecisionConstants.APPROVE));
        when(styleService.listByProcessId(100L)).thenReturn(List.of());
        when(platformReviewMapper.selectByProcessAndBranch(100L, "MAIN")).thenReturn(List.of());
        mockActiveVideoTasks(List.of());

        LaunchTaskDetailRespDTO detail = taskService.getTaskDetail(1L, "task-1");

        assertEquals(true, detail.getFrozen());
        assertNull(detail.getWaitingActionTaskId());
        assertNull(detail.getWaitingActionNodeCode());
    }

    private void mockActiveVideoTasks(List<Task> tasks) {
        when(taskQuery.processInstanceId("pi-1")).thenReturn(taskQuery);
        when(taskQuery.active()).thenReturn(taskQuery);
        when(taskQuery.list()).thenReturn(tasks);
    }

    private Task videoTask(String nodeCode, String taskId) {
        Task video = mock(Task.class);
        when(video.getFormKey()).thenReturn(nodeCode);
        lenient().when(video.getId()).thenReturn(taskId);
        return video;
    }

    @Test
    public void testGetTaskDetail_manualLaunchBranchType() {
        mockTaskQuery();
        when(taskQuery.singleResult()).thenReturn(task);
        when(task.getFormKey()).thenReturn(NodeCodeConstants.MANUAL_PRODUCT_LAUNCH);
        when(task.getProcessInstanceId()).thenReturn("pi-1");
        when(runtimeService.getVariable("pi-1", NodeCodeConstants.VAR_PROCESS_ID)).thenReturn(100L);
        when(nodeHandlerFactory.get(NodeCodeConstants.MANUAL_PRODUCT_LAUNCH)).thenReturn(nodeHandler);
        when(nodeHandler.allowedDecisions(task)).thenReturn(List.of(NodeDecisionConstants.APPROVE));
        when(styleService.listByProcessId(100L)).thenReturn(List.of());
        when(platformReviewMapper.selectByProcessAndBranch(100L, "MANUAL_PAGE_BRANCH")).thenReturn(List.of());
        mockActiveVideoTasks(List.of());

        LaunchTaskDetailRespDTO detail = taskService.getTaskDetail(1L, "task-1");

        assertEquals("MANUAL_PAGE_BRANCH", detail.getBranchType());
        assertEquals(true, detail.getFrozen());
        assertNotNull(detail.getPlatforms());
        assertTrue(detail.getPlatforms().isEmpty());
    }

    // ========== getTaskPage ==========

    private void mockPageQuery(List<Task> tasks) {
        when(flowableTaskService.createTaskQuery()).thenReturn(taskQuery);
        when(taskQuery.processDefinitionKey(anyString())).thenReturn(taskQuery);
        when(taskQuery.taskFormKey(anyString())).thenReturn(taskQuery);
        lenient().when(taskQuery.taskAssignee(anyString())).thenReturn(taskQuery);
        when(taskQuery.includeProcessVariables()).thenReturn(taskQuery);
        when(taskQuery.orderByTaskCreateTime()).thenReturn(taskQuery);
        when(taskQuery.desc()).thenReturn(taskQuery);
        when(taskQuery.list()).thenReturn(tasks);
    }

    private Task mockPageTask(String taskId, Long processId, String assignee) {
        Task pageTask = mock(Task.class);
        lenient().when(pageTask.getId()).thenReturn(taskId);
        lenient().when(pageTask.getFormKey()).thenReturn(NodeCodeConstants.SAMPLE_DELIVERY);
        lenient().when(pageTask.getName()).thenReturn("样衣交付");
        lenient().when(pageTask.getAssignee()).thenReturn(assignee);
        lenient().when(pageTask.getCreateTime()).thenReturn(new Date());
        when(pageTask.getProcessVariables()).thenReturn(Map.of(NodeCodeConstants.VAR_PROCESS_ID, processId));
        return pageTask;
    }

    private LaunchProcessDO mockProcess(Long id, String developYear) {
        LaunchProcessDO process = LaunchProcessDO.builder()
                .id(id).businessKey("BK-" + id).developYear(developYear).season("夏")
                .mainPlatform("TAOBAO").keyStyle(false)
                .status(LaunchProcessStatusEnum.RUNNING.getStatus())
                .sampleDeliveryStartTime(LocalDateTime.now()).build();
        return process;
    }

    @Test
    public void testGetTaskPage_onlyMine() {
        Task pageTask = mockPageTask("task-1", 100L, "1");
        mockPageQuery(List.of(pageTask));
        when(processMapper.selectByIds(List.of(100L))).thenReturn(List.of(mockProcess(100L, "2026")));
        LaunchTaskPageReqDTO req = new LaunchTaskPageReqDTO();
        req.setNodeCode(NodeCodeConstants.SAMPLE_DELIVERY);

        PageResult<LaunchTaskRespDTO> page = taskService.getTaskPage(1L, req);

        verify(taskQuery).taskAssignee("1");
        assertEquals(1, page.getTotal());
        LaunchTaskRespDTO resp = page.getList().get(0);
        assertEquals("task-1", resp.getTaskId());
        assertEquals(100L, resp.getProcessId());
        assertEquals("BK-100", resp.getBusinessKey());
        assertEquals(NodeCodeConstants.SAMPLE_DELIVERY, resp.getNodeCode());
        assertEquals("样衣交付", resp.getNodeName());
        assertEquals("2026", resp.getDevelopYear());
        assertEquals(1L, resp.getAssigneeId());
        assertEquals(false, resp.getOverdue());
        assertEquals(false, resp.getFrozen());
        assertNotNull(resp.getCreateTime());
    }

    @Test
    public void testGetTaskPage_allUsers() {
        mockPageQuery(List.of());
        LaunchTaskPageReqDTO req = new LaunchTaskPageReqDTO();
        req.setNodeCode(NodeCodeConstants.SAMPLE_DELIVERY);
        req.setOnlyMine(false);

        PageResult<LaunchTaskRespDTO> page = taskService.getTaskPage(1L, req);

        verify(taskQuery, never()).taskAssignee(anyString());
        assertEquals(0, page.getTotal());
    }

    @Test
    public void testGetTaskPage_filterByDevelopYear() {
        Task task1 = mockPageTask("task-1", 100L, "1");
        Task task2 = mockPageTask("task-2", 200L, "1");
        mockPageQuery(List.of(task1, task2));
        when(processMapper.selectByIds(anyCollection()))
                .thenReturn(List.of(mockProcess(100L, "2026"), mockProcess(200L, "2027")));
        LaunchTaskPageReqDTO req = new LaunchTaskPageReqDTO();
        req.setNodeCode(NodeCodeConstants.SAMPLE_DELIVERY);
        req.setDevelopYear("2027");

        PageResult<LaunchTaskRespDTO> page = taskService.getTaskPage(1L, req);

        assertEquals(1, page.getTotal());
        assertEquals("task-2", page.getList().get(0).getTaskId());
    }

    @Test
    public void testGetTaskPage_planEndTimePast_overdue() {
        Task pageTask = mockPageTask("task-1", 100L, "1");
        mockPageQuery(List.of(pageTask));
        when(processMapper.selectByIds(List.of(100L))).thenReturn(List.of(mockProcess(100L, "2026")));
        LocalDateTime planEnd = LocalDateTime.now().minusHours(1);
        when(nodePlanMapper.selectListByProcessIds(List.of(100L))).thenReturn(List.of(
                LaunchNodePlanDO.builder().processId(100L).nodeCode(NodeCodeConstants.SAMPLE_DELIVERY)
                        .planEndTime(planEnd).build()));
        LaunchTaskPageReqDTO req = new LaunchTaskPageReqDTO();
        req.setNodeCode(NodeCodeConstants.SAMPLE_DELIVERY);

        PageResult<LaunchTaskRespDTO> page = taskService.getTaskPage(1L, req);

        LaunchTaskRespDTO resp = page.getList().get(0);
        assertEquals(planEnd, resp.getPlanEndTime());
        assertEquals(true, resp.getOverdue());
    }

    @Test
    public void testGetTaskPage_planEndTimeFuture_notOverdue() {
        Task pageTask = mockPageTask("task-1", 100L, "1");
        mockPageQuery(List.of(pageTask));
        when(processMapper.selectByIds(List.of(100L))).thenReturn(List.of(mockProcess(100L, "2026")));
        LocalDateTime planEnd = LocalDateTime.now().plusHours(1);
        when(nodePlanMapper.selectListByProcessIds(List.of(100L))).thenReturn(List.of(
                LaunchNodePlanDO.builder().processId(100L).nodeCode(NodeCodeConstants.SAMPLE_DELIVERY)
                        .planEndTime(planEnd).build()));
        LaunchTaskPageReqDTO req = new LaunchTaskPageReqDTO();
        req.setNodeCode(NodeCodeConstants.SAMPLE_DELIVERY);

        PageResult<LaunchTaskRespDTO> page = taskService.getTaskPage(1L, req);

        LaunchTaskRespDTO resp = page.getList().get(0);
        assertEquals(planEnd, resp.getPlanEndTime());
        assertEquals(false, resp.getOverdue());
    }

    @Test
    public void testGetTaskPage_blankFiltersIgnored() {
        // 前端未填写的搜索框以空串提交（developYear=&mainPlatform=），应等同于不过滤
        Task pageTask = mockPageTask("task-1", 100L, "1");
        mockPageQuery(List.of(pageTask));
        when(processMapper.selectByIds(List.of(100L))).thenReturn(List.of(mockProcess(100L, "2026")));
        LaunchTaskPageReqDTO req = new LaunchTaskPageReqDTO();
        req.setNodeCode(NodeCodeConstants.SAMPLE_DELIVERY);
        req.setDevelopYear("");
        req.setMainPlatform("");
        req.setCreator("");

        PageResult<LaunchTaskRespDTO> page = taskService.getTaskPage(1L, req);

        assertEquals(1, page.getTotal());
        assertEquals("task-1", page.getList().get(0).getTaskId());
    }

}