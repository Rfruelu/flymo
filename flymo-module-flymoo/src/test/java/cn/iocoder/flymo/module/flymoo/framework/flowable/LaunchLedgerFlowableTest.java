package cn.iocoder.flymo.module.flymoo.framework.flowable;

import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.module.flymoo.controller.admin.ledger.vo.LaunchLedgerPageReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.ledger.vo.LaunchLedgerRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.LaunchProcessCreateReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.LaunchTargetDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.LaunchTaskPageReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.LaunchTaskRespDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationTaskDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.process.LaunchProcessDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.style.LaunchStyleDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchNodePlanDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchTaskRecordDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationTaskMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.process.LaunchProcessMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.style.LaunchStyleMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchNodeOutputMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchNodePlanMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchTaskRecordMapper;
import cn.iocoder.flymo.module.flymoo.enums.AiGenTypeEnum;
import cn.iocoder.flymo.module.flymoo.enums.AiGenerationStatusEnum;
import cn.iocoder.flymo.module.flymoo.enums.LaunchProcessStatusEnum;
import cn.iocoder.flymo.module.flymoo.enums.NodeCodeConstants;
import cn.iocoder.flymo.module.flymoo.enums.NodeDecisionConstants;
import cn.iocoder.flymo.module.flymoo.service.ledger.LaunchLedgerService;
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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * 043 进度台账只读聚合集成测试：真实 Flowable 引擎 + H2。
 *
 * <p>验证台账当前节点/责任人/逾期与任务中心口径一致；只读聚合不写任何业务表；
 * 款号+颜色跨进行中流程冲突提示；上新节点冻结实时读取流程变量；空数据/过滤无结果不报错。</p>
 */
@Sql(scripts = "/sql/create_tables.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
@Sql(scripts = "/sql/clean.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
public class LaunchLedgerFlowableTest extends BaseFlymooFlowableUnitTest {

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
    private LaunchLedgerService ledgerService;

    @Resource
    private LaunchProcessMapper processMapper;
    @Resource
    private LaunchStyleMapper styleMapper;
    @Resource
    private LaunchTaskRecordMapper recordMapper;
    @Resource
    private LaunchNodePlanMapper nodePlanMapper;
    @Resource
    private LaunchNodeOutputMapper nodeOutputMapper;
    @Resource
    private AiGenerationTaskMapper aiTaskMapper;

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
        deploymentIds.add(repositoryService.createDeployment()
                .addClasspathResource(resource).deploy().getId());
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

    private LaunchLedgerRespDTO singleRow(LaunchLedgerPageReqDTO req) {
        PageResult<LaunchLedgerRespDTO> page = ledgerService.getLedgerPage(req);
        assertEquals(1, page.getTotal());
        return page.getList().get(0);
    }

    private LaunchLedgerPageReqDTO allReq() {
        LaunchLedgerPageReqDTO req = new LaunchLedgerPageReqDTO();
        req.setPageNo(1);
        req.setPageSize(10);
        return req;
    }

    private long[] tableCounts() {
        return new long[]{
                processMapper.selectCount(),
                styleMapper.selectCount(),
                recordMapper.selectCount(),
                nodePlanMapper.selectCount(),
                nodeOutputMapper.selectCount(),
                aiTaskMapper.selectCount(),
                flowableTaskService.createTaskQuery()
                        .processDefinitionKey(NodeCodeConstants.PROCESS_DEFINITION_KEY).active().count()
        };
    }

    @Test
    public void testLedger_matchesTaskCenter_andReadOnly() {
        deploy("bpmn/flymoo-test-simple.bpmn20.xml");
        Long processId = processService.create(1L, buildCreateReq("BK-LEDGER-001"));
        LaunchProcessDO process = processMapper.selectById(processId);
        Task flowableTask = flowableTaskService.createTaskQuery()
                .processInstanceId(process.getProcessInstanceId()).singleResult();

        LaunchStyleDO style = LaunchStyleDO.builder()
                .processId(processId).styleNo("S-L-001").styleName("连衣裙").color("红").sort(1).build();
        styleMapper.insert(style);
        nodePlanMapper.insert(LaunchNodePlanDO.builder().processId(processId)
                .nodeCode(NodeCodeConstants.SAMPLE_DELIVERY)
                .planStartTime(LocalDateTime.now().minusHours(2))
                .planEndTime(LocalDateTime.now().minusMinutes(30)).planDuration(60).build());
        recordMapper.insert(LaunchTaskRecordDO.builder().processId(processId)
                .nodeCode(NodeCodeConstants.COPY_REVIEW).operatorId(3L)
                .decision(NodeDecisionConstants.RETURN_COPY_OUTPUT).comment("文案不行")
                .formData(Map.of("externalOrderNo", "EXT-2026-9")).build());
        recordMapper.insert(LaunchTaskRecordDO.builder().processId(processId)
                .nodeCode(NodeCodeConstants.COPY_REVIEW).operatorId(3L)
                .decision(NodeDecisionConstants.APPROVE).comment("ok").build());
        aiTaskMapper.insert(AiGenerationTaskDO.builder().processId(processId)
                .nodeCode(NodeCodeConstants.IMAGE_GENERATION).styleId(0L)
                .genType(AiGenTypeEnum.IMAGE.getType()).modelId(1L)
                .status(AiGenerationStatusEnum.FAILED.getStatus()).errorMsg("provider timeout").build());

        long[] before = tableCounts();

        LaunchTaskPageReqDTO taskReq = new LaunchTaskPageReqDTO();
        taskReq.setNodeCode(NodeCodeConstants.SAMPLE_DELIVERY);
        taskReq.setOnlyMine(true);
        PageResult<LaunchTaskRespDTO> taskPage = taskService.getTaskPage(1L, taskReq);
        assertEquals(1, taskPage.getTotal());
        LaunchTaskRespDTO taskRow = taskPage.getList().get(0);

        LaunchLedgerRespDTO row = singleRow(allReq());

        // 上下文与任务中心口径一致：同一活动任务、同一节点/责任人/计划/逾期/冻结
        assertEquals(processId, row.getProcessId());
        assertEquals("BK-LEDGER-001", row.getBusinessKey());
        assertEquals(style.getId(), row.getStyleId());
        assertEquals("S-L-001", row.getStyleNo());
        assertEquals("红", row.getColor());
        assertEquals("进行中", row.getProcessStatusName());
        assertEquals(taskRow.getTaskId(), row.getCurrentTaskId());
        assertEquals(flowableTask.getId(), row.getCurrentTaskId());
        assertEquals(taskRow.getNodeCode(), row.getCurrentNodeCode());
        assertEquals(NodeCodeConstants.SAMPLE_DELIVERY, row.getCurrentNodeCode());
        assertEquals("样衣交付", row.getCurrentNodeName());
        assertEquals(taskRow.getAssigneeId(), row.getAssigneeId());
        assertEquals(1L, row.getAssigneeId());
        assertEquals(taskRow.getOverdue(), row.getOverdue());
        assertTrue(row.getOverdue());
        assertEquals(taskRow.getFrozen(), row.getFrozen());
        assertFalse(row.getFrozen());
        assertNotNull(row.getPlanEndTime());
        assertNotNull(row.getStayMinutes());
        assertTrue(row.getStayMinutes() >= 0);
        assertEquals(1, row.getActiveTasks().size());
        // 驳回与外单号来自任务记录（只读快照）
        assertNotNull(row.getLastReject());
        assertEquals(NodeDecisionConstants.RETURN_COPY_OUTPUT, row.getLastReject().getDecision());
        assertEquals("文案不行", row.getLastReject().getComment());
        assertEquals("EXT-2026-9", row.getExternalOrderNo());
        // 流程级 AI 任务关联到款式行
        assertEquals(1, row.getAiTaskCount());
        assertEquals(1, row.getAiFailedCount());
        assertEquals("provider timeout", row.getAiTasks().get(0).getErrorMsg());

        // 台账只读：业务表与 Flowable 活动任务数均不变，流程状态保持 RUNNING
        assertArrayEquals(before, tableCounts());
        assertEquals(LaunchProcessStatusEnum.RUNNING.getStatus(),
                processMapper.selectById(processId).getStatus());
        assertNotNull(flowableTaskService.createTaskQuery().taskId(flowableTask.getId()).singleResult());
    }

    @Test
    public void testLedger_conflictOnlyAcrossRunning_andEmptyFiltersSafe() {
        deploy("bpmn/flymoo-test-simple.bpmn20.xml");
        Long p1 = processService.create(1L, buildCreateReq("BK-CONF-A"));
        Long p2 = processService.create(1L, buildCreateReq("BK-CONF-B"));
        styleMapper.insert(LaunchStyleDO.builder()
                .processId(p1).styleNo("S-DUP").styleName("外套").color("黑").sort(1).build());
        styleMapper.insert(LaunchStyleDO.builder()
                .processId(p2).styleNo("S-DUP").styleName("外套").color("黑").sort(1).build());

        LaunchLedgerPageReqDTO req = allReq();
        req.setConflictOnly(true);
        PageResult<LaunchLedgerRespDTO> conflictPage = ledgerService.getLedgerPage(req);
        assertEquals(2, conflictPage.getTotal());
        for (LaunchLedgerRespDTO row : conflictPage.getList()) {
            assertTrue(row.getConflict());
            assertEquals(List.of(p1, p2).stream().sorted().toList(), row.getConflictProcessIds());
            assertTrue(row.getConflictBusinessKeys().containsAll(List.of("BK-CONF-A", "BK-CONF-B")));
            assertTrue(row.getConflictMessage().contains("2 个进行中流程"));
        }

        LaunchLedgerPageReqDTO missReq = allReq();
        missReq.setBusinessKey("BK-NOT-EXISTS");
        PageResult<LaunchLedgerRespDTO> empty = ledgerService.getLedgerPage(missReq);
        assertEquals(0, empty.getTotal());
        assertTrue(empty.getList().isEmpty());
    }

    @Test
    public void testLedger_frozenReadsVideoReviewApproved_realtime() {
        deploy("bpmn/flymoo-test-product-launch.bpmn20.xml");
        when(taskCandidateInvoker.calculateUsersByTask(any())).thenReturn(new LinkedHashSet<>(List.of(6L, 7L)));
        LaunchProcessCreateReqDTO req = buildCreateReq("BK-LEDGER-FROZEN");
        LaunchTargetDTO jd = new LaunchTargetDTO();
        jd.setPlatformCode("JD");
        jd.setAssignee(7L);
        jd.setDeadline(LocalDateTime.of(2026, 12, 2, 0, 0));
        req.setLaunchTargets(List.of(req.getLaunchTargets().get(0), jd));
        Long processId = processService.create(1L, req);
        styleMapper.insert(LaunchStyleDO.builder()
                .processId(processId).styleNo("S-FRZ").styleName("半身裙").color("白").sort(1).build());

        LaunchLedgerRespDTO frozenRow = singleRow(allReq());
        assertTrue(frozenRow.getFrozen());
        assertEquals(3, frozenRow.getActiveTasks().size());
        assertTrue(frozenRow.getActiveTasks().stream()
                .filter(t -> NodeCodeConstants.PRODUCT_LAUNCH.equals(t.getNodeCode()))
                .allMatch(t -> Boolean.TRUE.equals(t.getFrozen())));

        runtimeService.setVariable(processMapper.selectById(processId).getProcessInstanceId(),
                "videoReviewApproved", true);

        LaunchLedgerRespDTO unlockedRow = singleRow(allReq());
        assertFalse(unlockedRow.getFrozen());
        assertTrue(unlockedRow.getActiveTasks().stream()
                .noneMatch(t -> Boolean.TRUE.equals(t.getFrozen())));
    }
}
