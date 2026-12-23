package cn.iocoder.flymo.module.flymoo.framework.flowable;

import cn.iocoder.flymo.framework.common.exception.ServiceException;
import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.LaunchProcessCreateReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.LaunchTargetDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.CompleteTaskReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.LaunchTaskDetailRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.LaunchTaskPageReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.LaunchTaskRespDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.process.LaunchProcessDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchTaskRecordDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.process.LaunchProcessMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchTaskRecordMapper;
import cn.iocoder.flymo.module.flymoo.enums.LaunchProcessStatusEnum;
import cn.iocoder.flymo.module.flymoo.enums.NodeCodeConstants;
import cn.iocoder.flymo.module.flymoo.enums.NodeDecisionConstants;
import cn.iocoder.flymo.module.flymoo.service.process.LaunchProcessServiceImpl;
import cn.iocoder.flymo.module.flymoo.service.task.LaunchTaskServiceImpl;
import jakarta.annotation.Resource;
import org.flowable.engine.HistoryService;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.task.api.Task;
import org.flowable.variable.api.history.HistoricVariableInstance;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.redisson.api.RLock;
import org.springframework.test.context.jdbc.Sql;

import java.time.LocalDateTime;
import java.util.ArrayList;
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
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.TASK_ALREADY_COMPLETED;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.TASK_PROCESSING;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.doAnswer;

/**
 * 002 启动与任务办理闭环集成测试：真实 Flowable 引擎 + H2 + 真实 bpm/flymoo Service 与事件监听器。
 *
 * <p>覆盖：创建流程（RUNNING + 实例 + 首个任务）→ 任务列表/详情 → 完成（记录落库 + 决定变量 + 推进）
 * → 流程结束回写 COMPLETED；重复办理 TASK_ALREADY_COMPLETED；并发办理仅一个成功（TASK_PROCESSING）。</p>
 */
@Sql(scripts = "/sql/create_tables.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
@Sql(scripts = "/sql/clean.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
public class LaunchClosedLoopFlowableTest extends BaseFlymooFlowableUnitTest {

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
    private LaunchTaskServiceImpl taskService;

    @Resource
    private LaunchProcessMapper processMapper;
    @Resource
    private LaunchTaskRecordMapper recordMapper;

    private final List<String> deploymentIds = new ArrayList<>();

    @BeforeEach
    public void setUp() {
        mockFlowableBackedServices(repositoryService);
        deploymentIds.add(repositoryService.createDeployment()
                .addClasspathResource("bpmn/flymoo-test-simple.bpmn20.xml").deploy().getId());
    }

    @AfterEach
    public void tearDown() {
        deploymentIds.forEach(id -> repositoryService.deleteDeployment(id, true));
    }

    private LaunchProcessCreateReqDTO buildCreateReq(String businessKey) {
        LaunchProcessCreateReqDTO req = new LaunchProcessCreateReqDTO();
        req.setBusinessKey(businessKey);
        req.setDevelopYear("2026");
        req.setSeason("夏");
        req.setMainPlatform("TAOBAO");
        req.setKeyStyle(false);
        req.setSampleDeliveryStartTime(LocalDateTime.of(2026, 11, 20, 10, 0));
        req.setAssignees(Map.of("sampleDeliveryAssignee", "1"));
        req.setStylingPlanReviewerIds(List.of(3L, 4L));
        req.setPageReviewerIds(List.of(5L));
        LaunchTargetDTO target = new LaunchTargetDTO();
        target.setPlatformCode("TAOBAO");
        target.setAssignee(6L);
        target.setDeadline(LocalDateTime.of(2026, 12, 1, 0, 0));
        req.setLaunchTargets(List.of(target));
        req.setNeedStillImageColorCorrection(true);
        req.setNeedVideoScriptProduction(false);
        return req;
    }

    private Task firstTask(Long processId) {
        LaunchProcessDO process = processMapper.selectById(processId);
        List<Task> tasks = flowableTaskService.createTaskQuery()
                .processInstanceId(process.getProcessInstanceId()).list();
        assertEquals(1, tasks.size());
        return tasks.get(0);
    }

    private CompleteTaskReqDTO buildCompleteReq(String taskId) {
        CompleteTaskReqDTO req = new CompleteTaskReqDTO();
        req.setTaskId(taskId);
        req.setDecision(NodeDecisionConstants.APPROVE);
        req.setComment("同意");
        return req;
    }

    @Test
    public void testClosedLoop() {
        // 1. 创建流程：业务主表 RUNNING + Flowable 实例 + 首个任务
        LaunchProcessCreateReqDTO createReq = buildCreateReq("BK-LOOP-001");
        Long processId = processService.create(1L, createReq);
        LaunchProcessDO process = processMapper.selectById(processId);
        assertEquals(LaunchProcessStatusEnum.RUNNING.getStatus(), process.getStatus());
        assertNotNull(process.getProcessInstanceId());
        ProcessInstance instance = runtimeService.createProcessInstanceQuery()
                .processInstanceId(process.getProcessInstanceId()).singleResult();
        assertNotNull(instance);
        assertEquals(processId, runtimeService.getVariable(instance.getId(), NodeCodeConstants.VAR_PROCESS_ID));
        assertEquals(createReq.getSampleDeliveryStartTime(),
                runtimeService.getVariable(instance.getId(), NodeCodeConstants.VAR_SAMPLE_DELIVERY_START_TIME));
        Task task = firstTask(processId);
        assertEquals(NodeCodeConstants.SAMPLE_DELIVERY, task.getFormKey());
        assertEquals("1", task.getAssignee());

        // 2. 任务列表：onlyMine 命中办理人，非办理人查不到
        LaunchTaskPageReqDTO pageReq = new LaunchTaskPageReqDTO();
        pageReq.setNodeCode(NodeCodeConstants.SAMPLE_DELIVERY);
        PageResult<LaunchTaskRespDTO> page = taskService.getTaskPage(1L, pageReq);
        assertEquals(1, page.getTotal());
        assertEquals(task.getId(), page.getList().get(0).getTaskId());
        assertEquals(processId, page.getList().get(0).getProcessId());
        assertEquals("BK-LOOP-001", page.getList().get(0).getBusinessKey());
        assertEquals(0, taskService.getTaskPage(2L, pageReq).getTotal());

        // 3. 任务详情
        LaunchTaskDetailRespDTO detail = taskService.getTaskDetail(1L, task.getId());
        assertEquals(processId, detail.getProcessId());
        assertEquals(NodeCodeConstants.SAMPLE_DELIVERY, detail.getNodeCode());
        assertTrue(detail.getAllowedDecisions().contains(NodeDecisionConstants.APPROVE));
        assertEquals(false, detail.getFrozen());

        // 4. 完成任务：记录落库 + 决定流程变量 + 流程推进至结束
        taskService.completeTask(1L, buildCompleteReq(task.getId()));
        List<LaunchTaskRecordDO> records = recordMapper.selectListByProcessIdAndNodeCode(
                processId, NodeCodeConstants.SAMPLE_DELIVERY);
        assertEquals(1, records.size());
        assertEquals(NodeDecisionConstants.APPROVE, records.get(0).getDecision());
        assertEquals("同意", records.get(0).getComment());
        assertEquals(1L, records.get(0).getOperatorId());
        // 决定变量随 complete 写执行作用域（localScope=false），是网关可读的流程变量而非 task-local；
        // 流程结束后从历史变量实例核验其已持久化（审计意图不变，作用域与生产 BPMN 各 *Decision 网关一致）
        HistoricVariableInstance decisionVar = historyService.createHistoricVariableInstanceQuery()
                .processInstanceId(process.getProcessInstanceId()).variableName("sampleDeliveryDecision").singleResult();
        assertNotNull(decisionVar);
        assertEquals(NodeDecisionConstants.APPROVE, decisionVar.getValue());
        assertNull(runtimeService.createProcessInstanceQuery()
                .processInstanceId(process.getProcessInstanceId()).singleResult());

        // 5. 流程结束事件 → 业务主表 COMPLETED
        assertEquals(LaunchProcessStatusEnum.COMPLETED.getStatus(),
                processMapper.selectById(processId).getStatus());
        assertEquals(0, taskService.getTaskPage(1L, pageReq).getTotal());
    }

    @Test
    public void testCreate_duplicateBusinessKey() {
        Long first = processService.create(1L, buildCreateReq("BK-LOOP-002"));
        Long second = processService.create(1L, buildCreateReq("BK-LOOP-002"));

        assertEquals(first, second);
        assertEquals(1, processMapper.selectCount());
    }

    @Test
    public void testComplete_repeat_alreadyCompleted() {
        Long processId = processService.create(1L, buildCreateReq("BK-LOOP-003"));
        Task task = firstTask(processId);
        CompleteTaskReqDTO req = buildCompleteReq(task.getId());
        taskService.completeTask(1L, req);

        assertServiceException(() -> taskService.completeTask(1L, req), TASK_ALREADY_COMPLETED);

        assertEquals(1, recordMapper.selectListByProcessIdAndNodeCode(
                processId, NodeCodeConstants.SAMPLE_DELIVERY).size());
        assertEquals(LaunchProcessStatusEnum.COMPLETED.getStatus(),
                processMapper.selectById(processId).getStatus());
    }

    @Test
    public void testComplete_concurrent_onlyOneSucceeds() throws Exception {
        Long processId = processService.create(1L, buildCreateReq("BK-LOOP-004"));
        Task task = firstTask(processId);
        CompleteTaskReqDTO req = buildCompleteReq(task.getId());

        // 模拟线程 A 持锁慢办理：tryLock 成功后阻塞，线程 B 此时 tryLock 失败 → TASK_PROCESSING
        String lockKey = "flymoo:task:complete:" + task.getId();
        RLock rLock = redissonClient.getLock(lockKey);
        ReentrantLock real = REAL_LOCKS.get(lockKey);
        CountDownLatch acquired = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicBoolean firstHolder = new AtomicBoolean(true);
        // doAnswer 重新打桩，避免 when() 触发默认 answer 导致主线程误持锁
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
            Future<?> threadA = pool.submit(() -> taskService.completeTask(1L, req));
            assertTrue(acquired.await(5, TimeUnit.SECONDS));
            Future<ServiceException> threadB = pool.submit(() -> {
                try {
                    taskService.completeTask(1L, req);
                    return null;
                } catch (ServiceException e) {
                    return e;
                }
            });
            ServiceException exception = threadB.get(5, TimeUnit.SECONDS);
            assertNotNull(exception);
            assertEquals(TASK_PROCESSING.getCode(), exception.getCode());

            release.countDown();
            threadA.get(10, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        // 仅一次成功办理：记录 1 行，流程结束
        assertEquals(1, recordMapper.selectListByProcessIdAndNodeCode(
                processId, NodeCodeConstants.SAMPLE_DELIVERY).size());
        assertEquals(LaunchProcessStatusEnum.COMPLETED.getStatus(),
                processMapper.selectById(processId).getStatus());
        assertNull(runtimeService.createProcessInstanceQuery()
                .processInstanceId(processMapper.selectById(processId).getProcessInstanceId()).singleResult());
    }

}