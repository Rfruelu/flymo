package cn.iocoder.flymo.module.flymoo.service.report;

import cn.iocoder.flymo.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.flymo.module.flymoo.controller.admin.report.vo.LaunchEfficiencyOverdueNodeDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.report.vo.LaunchEfficiencyReportReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.report.vo.LaunchEfficiencyReportRespDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationCallDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationTaskDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.process.LaunchProcessDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.sample.SampleDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.sample.SampleFlowDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.sample.SampleInventoryDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.sample.SampleInventoryItemDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.style.LaunchStyleDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchNodePlanDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchTaskRecordDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationCallMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationTaskMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.process.LaunchProcessMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.sample.SampleFlowMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.sample.SampleInventoryItemMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.sample.SampleInventoryMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.sample.SampleMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.style.LaunchStyleMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchNodePlanMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchTaskRecordMapper;
import cn.iocoder.flymo.module.flymoo.enums.AiGenerationStatusEnum;
import cn.iocoder.flymo.module.flymoo.enums.LaunchProcessStatusEnum;
import cn.iocoder.flymo.module.flymoo.enums.SampleActionEnum;
import cn.iocoder.flymo.module.flymoo.enums.SampleDiffTypeEnum;
import cn.iocoder.flymo.module.flymoo.enums.SampleInventoryStatusEnum;
import cn.iocoder.flymo.module.flymoo.enums.SampleStatusEnum;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link LaunchEfficiencyReportServiceImpl} 的单元测试（H2 真实 DB，工单 045）
 */
@Import({LaunchEfficiencyReportServiceImpl.class})
public class LaunchEfficiencyReportServiceImplTest extends BaseDbUnitTest {

    @Resource
    private LaunchEfficiencyReportServiceImpl reportService;
    @Resource
    private LaunchProcessMapper processMapper;
    @Resource
    private LaunchStyleMapper styleMapper;
    @Resource
    private LaunchTaskRecordMapper recordMapper;
    @Resource
    private LaunchNodePlanMapper nodePlanMapper;
    @Resource
    private AiGenerationTaskMapper aiTaskMapper;
    @Resource
    private AiGenerationCallMapper aiCallMapper;
    @Resource
    private SampleMapper sampleMapper;
    @Resource
    private SampleFlowMapper sampleFlowMapper;
    @Resource
    private SampleInventoryMapper sampleInventoryMapper;
    @Resource
    private SampleInventoryItemMapper sampleInventoryItemMapper;

    private int seq = 0;

    private LaunchProcessDO insertProcess(String businessKey, Integer status,
                                          LocalDateTime createTime, LocalDateTime updateTime) {
        LaunchProcessDO process = LaunchProcessDO.builder()
                .processInstanceId("pi-" + businessKey)
                .businessKey(businessKey)
                .developYear("2026").season("夏").mainPlatform("TAOBAO")
                .keyStyle(false).status(status)
                .build();
        process.setCreateTime(createTime);
        process.setUpdateTime(updateTime);
        processMapper.insert(process);
        return process;
    }

    private LaunchStyleDO insertStyle(Long processId, String styleNo, String color) {
        LaunchStyleDO style = LaunchStyleDO.builder()
                .processId(processId).styleNo(styleNo).styleName("连衣裙").color(color).sort(++seq)
                .build();
        styleMapper.insert(style);
        return style;
    }

    private void insertRecord(Long processId, String nodeCode, Long operatorId, LocalDateTime createTime) {
        LaunchTaskRecordDO record = LaunchTaskRecordDO.builder()
                .taskId("t-" + (++seq)).processId(processId).nodeCode(nodeCode)
                .operatorId(operatorId).decision("APPROVE").comment("")
                .build();
        record.setCreateTime(createTime);
        recordMapper.insert(record);
    }

    private void insertPlan(Long processId, String nodeCode, LocalDateTime planEndTime) {
        LaunchNodePlanDO plan = LaunchNodePlanDO.builder()
                .processId(processId).nodeCode(nodeCode)
                .planStartTime(planEndTime.minusHours(1)).planEndTime(planEndTime).planDuration(60)
                .build();
        nodePlanMapper.insert(plan);
    }

    private AiGenerationTaskDO insertAiTask(Long processId, Integer status, LocalDateTime createTime) {
        AiGenerationTaskDO task = AiGenerationTaskDO.builder()
                .processId(processId).nodeCode("IMAGE_GENERATION").styleId(0L)
                .genType(1).modelId(1L).promptId(0L).promptTemplateCode("").promptVersion(0)
                .requestId("req-" + (++seq)).externalTaskId("").status(status)
                .errorMsg("").retryCount(0).requestFingerprint("").promptNegativePrompt("")
                .build();
        task.setCreateTime(createTime);
        aiTaskMapper.insert(task);
        return task;
    }

    private void insertCall(Long taskId, String status, LocalDateTime createTime) {
        AiGenerationCallDO call = AiGenerationCallDO.builder()
                .taskId(taskId).callType(AiGenerationCallDO.TYPE_IMAGE_GENERATION)
                .attemptNo(1).itemIndex(0).idempotencyKey("idem-" + (++seq))
                .requestFingerprint("").status(status).externalTaskId("")
                .providerPlatform("").providerModel("").sourceUrl("").errorMsg("")
                .build();
        call.setCreateTime(createTime);
        aiCallMapper.insert(call);
    }

    private SampleDO insertSample(String code, Long styleId, Long processId, Integer status,
                                  LocalDateTime borrowDueTime) {
        SampleDO sample = SampleDO.builder()
                .sampleCode(code).styleId(styleId).processId(processId)
                .styleNo("").styleName("").color("").status(status)
                .locationCode("A-01").borrower("张三").borrowDueTime(borrowDueTime)
                .remark("")
                .build();
        sampleMapper.insert(sample);
        return sample;
    }

    private void insertFlow(Long sampleId, String action, LocalDateTime createTime) {
        SampleFlowDO flow = SampleFlowDO.builder()
                .sampleId(sampleId).sampleCode("S").action(action)
                .fromStatus(0).toStatus(0).operatorId(1L)
                .locationCode("").borrower("").remark("")
                .build();
        flow.setCreateTime(createTime);
        sampleFlowMapper.insert(flow);
    }

    private SampleInventoryDO insertInventory(String no, Integer status, LocalDateTime completedTime) {
        SampleInventoryDO inventory = SampleInventoryDO.builder()
                .inventoryNo(no).scopeLocation("").status(status)
                .itemCount(0).scannedCount(0).diffCount(0).operatorId(1L)
                .completedTime(completedTime).remark("")
                .build();
        inventory.setCreateTime(completedTime != null ? completedTime : LocalDateTime.now());
        sampleInventoryMapper.insert(inventory);
        return inventory;
    }

    private void insertInventoryItem(Long inventoryId, Long sampleId, String diffType) {
        SampleInventoryItemDO item = SampleInventoryItemDO.builder()
                .inventoryId(inventoryId).sampleId(sampleId).sampleCode("S")
                .expectedStatus(0).expectedLocation("").scanned(true).actualLocation("")
                .diffType(diffType).remark("")
                .build();
        sampleInventoryItemMapper.insert(item);
    }

    private LaunchEfficiencyReportReqDTO req(LocalDate reportDate) {
        LaunchEfficiencyReportReqDTO req = new LaunchEfficiencyReportReqDTO();
        req.setReportDate(reportDate);
        return req;
    }

    @Test
    public void testGetReport_aggregatesAllMetricsForDay() {
        LocalDate day = LocalDate.now().minusDays(3);
        LocalDateTime start = day.atStartOfDay();
        LocalDateTime end = start.plusDays(1);
        LocalDateTime now = LocalDateTime.now();

        LaunchProcessDO p1 = insertProcess("BK-001", LaunchProcessStatusEnum.RUNNING.getStatus(),
                day.atTime(9, 0), day.atTime(9, 0));
        LaunchProcessDO p2 = insertProcess("BK-002", LaunchProcessStatusEnum.COMPLETED.getStatus(),
                day.atTime(10, 0), day.atTime(18, 0));
        // 创建与完成都在前一日边界外，不应计入
        insertProcess("BK-OUT", LaunchProcessStatusEnum.COMPLETED.getStatus(),
                start.minusSeconds(1), start.minusSeconds(1));

        LaunchStyleDO s1 = insertStyle(p1.getId(), "S-001", "红");
        LaunchStyleDO s2 = insertStyle(p1.getId(), "S-002", "蓝");
        LaunchStyleDO s3 = insertStyle(p2.getId(), "S-003", "红");

        insertRecord(p1.getId(), "NODE_A", 10L, day.atTime(9, 10));
        insertRecord(p1.getId(), "NODE_B", 20L, day.atTime(9, 40));
        insertRecord(p1.getId(), "NODE_C", 10L, day.atTime(10, 40));
        insertRecord(p2.getId(), "NODE_A", 10L, day.atTime(10, 10));
        insertRecord(p2.getId(), "NODE_B", 30L, day.atTime(10, 25));
        insertRecord(p1.getId(), "NODE_X", 99L, start.minusMinutes(1));

        insertPlan(p1.getId(), "COPY_REVIEW", day.atTime(8, 0));
        insertPlan(p1.getId(), "IMAGE_GENERATION", day.atTime(12, 0));
        insertPlan(p2.getId(), "COPY_REVIEW", day.atTime(11, 0));
        insertPlan(p2.getId(), "STILL_PHOTO", end.plusHours(1));

        AiGenerationTaskDO tSucc = insertAiTask(p1.getId(), AiGenerationStatusEnum.SUCCEEDED.getStatus(),
                day.atTime(10, 0));
        AiGenerationTaskDO tFail = insertAiTask(p1.getId(), AiGenerationStatusEnum.FAILED.getStatus(),
                day.atTime(10, 1));
        insertAiTask(p1.getId(), AiGenerationStatusEnum.OUTCOME_UNKNOWN.getStatus(), day.atTime(10, 2));
        insertAiTask(p1.getId(), AiGenerationStatusEnum.CANCELED.getStatus(), day.atTime(10, 3));
        insertAiTask(p1.getId(), AiGenerationStatusEnum.RUNNING.getStatus(), day.atTime(10, 4));
        insertAiTask(p1.getId(), AiGenerationStatusEnum.PENDING.getStatus(), day.atTime(10, 5));
        insertAiTask(p1.getId(), AiGenerationStatusEnum.SUCCEEDED.getStatus(), start.minusSeconds(1));

        insertCall(tSucc.getId(), AiGenerationCallDO.STATUS_SUCCEEDED, day.atTime(10, 10));
        insertCall(tSucc.getId(), AiGenerationCallDO.STATUS_FAILED, day.atTime(10, 11));
        insertCall(tFail.getId(), AiGenerationCallDO.STATUS_OUTCOME_UNKNOWN, day.atTime(10, 12));
        insertCall(tSucc.getId(), AiGenerationCallDO.STATUS_STARTED, day.atTime(10, 13));
        insertCall(tSucc.getId(), AiGenerationCallDO.STATUS_SUCCEEDED, start.minusSeconds(1));
        insertCall(null, AiGenerationCallDO.STATUS_SUCCEEDED, day.atTime(10, 14));

        SampleDO sm1 = insertSample("SY-001", s1.getId(), p1.getId(),
                SampleStatusEnum.BORROWED.getStatus(), now.minusDays(2));
        SampleDO sm2 = insertSample("SY-002", s2.getId(), p1.getId(),
                SampleStatusEnum.BORROWED.getStatus(), now.plusDays(2));
        SampleDO sm3 = insertSample("SY-003", s3.getId(), p2.getId(),
                SampleStatusEnum.IN_BOARD.getStatus(), null);
        SampleDO sm4 = insertSample("SY-004", s3.getId(), p2.getId(),
                SampleStatusEnum.BORROWED.getStatus(), now.minusDays(1));

        insertFlow(sm1.getId(), SampleActionEnum.BORROW.getAction(), day.atTime(9, 0));
        insertFlow(sm2.getId(), SampleActionEnum.RETURN.getAction(), day.atTime(9, 10));
        insertFlow(sm3.getId(), SampleActionEnum.RETURN_BOARD.getAction(), day.atTime(9, 20));
        insertFlow(sm4.getId(), SampleActionEnum.BORROW.getAction(), day.atTime(9, 30));
        insertFlow(sm1.getId(), SampleActionEnum.BORROW.getAction(), start.minusSeconds(1));

        SampleInventoryDO inv1 = insertInventory("INV-001", SampleInventoryStatusEnum.COMPLETED.getStatus(),
                day.atTime(15, 0));
        insertInventoryItem(inv1.getId(), sm1.getId(), SampleDiffTypeEnum.LOCATION_DIFF.getType());
        insertInventoryItem(inv1.getId(), sm2.getId(), SampleDiffTypeEnum.NORMAL.getType());
        insertInventoryItem(inv1.getId(), sm3.getId(), SampleDiffTypeEnum.MISSING.getType());
        SampleInventoryDO inv2 = insertInventory("INV-002", SampleInventoryStatusEnum.COMPLETED.getStatus(),
                day.atTime(16, 0));
        insertInventoryItem(inv2.getId(), sm4.getId(), SampleDiffTypeEnum.NORMAL.getType());
        SampleInventoryDO invOpen = insertInventory("INV-OPEN", SampleInventoryStatusEnum.OPEN.getStatus(), null);
        insertInventoryItem(invOpen.getId(), sm1.getId(), SampleDiffTypeEnum.MISSING.getType());
        SampleInventoryDO invOut = insertInventory("INV-OUT", SampleInventoryStatusEnum.COMPLETED.getStatus(),
                start.minusSeconds(1));
        insertInventoryItem(invOut.getId(), sm1.getId(), SampleDiffTypeEnum.MISSING.getType());

        LaunchEfficiencyReportRespDTO resp = reportService.getReport(req(day));

        assertEquals(day, resp.getReportDate());
        assertEquals(2L, resp.getStartedProcessCount());
        assertEquals(1L, resp.getCompletedProcessCount());
        assertEquals(3L, resp.getStyleCount());
        assertEquals(5L, resp.getTaskRecordCount());
        assertEquals(3L, resp.getOperatorCount());
        assertEquals(0, new BigDecimal("35.0").compareTo(resp.getAvgTransferMinutes()));
        assertEquals(3L, resp.getOverdueNodeCount());
        assertEquals(2, resp.getOverdueNodes().size());
        LaunchEfficiencyOverdueNodeDTO first = resp.getOverdueNodes().get(0);
        assertEquals("COPY_REVIEW", first.getNodeCode());
        assertEquals(2L, first.getOverdueCount());
        assertEquals(960L, first.getMaxOverdueMinutes());
        LaunchEfficiencyOverdueNodeDTO second = resp.getOverdueNodes().get(1);
        assertEquals("IMAGE_GENERATION", second.getNodeCode());
        assertEquals(1L, second.getOverdueCount());
        assertEquals(720L, second.getMaxOverdueMinutes());

        assertEquals(6L, resp.getAiTaskCount());
        assertEquals(1L, resp.getAiSuccessCount());
        assertEquals(1L, resp.getAiFailedCount());
        assertEquals(1L, resp.getAiOutcomeUnknownCount());
        assertEquals(1L, resp.getAiCanceledCount());
        assertEquals(2L, resp.getAiRunningCount());
        assertEquals(0, new BigDecimal("16.7").compareTo(resp.getAiSuccessRate()));
        assertEquals(4L, resp.getAiCallCount());
        assertEquals(1L, resp.getAiCallSuccessCount());
        assertEquals(1L, resp.getAiCallFailedCount());
        assertEquals(1L, resp.getAiCallOutcomeUnknownCount());
        assertEquals(1L, resp.getAiCallStartedCount());

        assertEquals(2L, resp.getSampleBorrowCount());
        assertEquals(1L, resp.getSampleReturnCount());
        assertEquals(1L, resp.getSampleReturnBoardCount());
        assertEquals(2L, resp.getSampleOverdueCount());
        assertEquals(2L, resp.getInventoryCompletedCount());
        assertEquals(2L, resp.getInventoryDiffCount());
    }

    @Test
    public void testGetReport_dayBoundariesStartInclusiveEndExclusive() {
        LocalDate day = LocalDate.now().minusDays(4);
        LocalDateTime start = day.atStartOfDay();
        LocalDateTime end = start.plusDays(1);

        LaunchProcessDO pStart = insertProcess("BK-START", LaunchProcessStatusEnum.RUNNING.getStatus(), start, start);
        LaunchProcessDO pEnd = insertProcess("BK-END", LaunchProcessStatusEnum.COMPLETED.getStatus(), end, end);
        insertProcess("BK-COMP", LaunchProcessStatusEnum.COMPLETED.getStatus(),
                start.minusHours(1), start);
        assertNotNull(pEnd.getId());

        insertRecord(pStart.getId(), "NODE_A", 10L, start);
        insertRecord(pStart.getId(), "NODE_B", 11L, end);

        insertPlan(pStart.getId(), "NODE_AT_END", end);
        insertPlan(pStart.getId(), "NODE_OVERDUE", end.minusMinutes(5));

        AiGenerationTaskDO tStart = insertAiTask(pStart.getId(),
                AiGenerationStatusEnum.SUCCEEDED.getStatus(), start);
        insertAiTask(pStart.getId(), AiGenerationStatusEnum.SUCCEEDED.getStatus(), end);
        insertCall(tStart.getId(), AiGenerationCallDO.STATUS_SUCCEEDED, start);
        insertCall(tStart.getId(), AiGenerationCallDO.STATUS_SUCCEEDED, end);
        insertCall(tStart.getId(), AiGenerationCallDO.STATUS_SUCCEEDED, start.minusSeconds(1));

        SampleDO sample = insertSample("SY-BND", 1L, pStart.getId(),
                SampleStatusEnum.IN_BOARD.getStatus(), null);
        insertFlow(sample.getId(), SampleActionEnum.BORROW.getAction(), start);
        insertFlow(sample.getId(), SampleActionEnum.BORROW.getAction(), end);

        SampleInventoryDO invStart = insertInventory("INV-START",
                SampleInventoryStatusEnum.COMPLETED.getStatus(), start);
        insertInventoryItem(invStart.getId(), sample.getId(), SampleDiffTypeEnum.MISSING.getType());
        SampleInventoryDO invEnd = insertInventory("INV-END",
                SampleInventoryStatusEnum.COMPLETED.getStatus(), end);
        insertInventoryItem(invEnd.getId(), sample.getId(), SampleDiffTypeEnum.MISSING.getType());
        SampleInventoryDO invBefore = insertInventory("INV-BEFORE",
                SampleInventoryStatusEnum.COMPLETED.getStatus(), start.minusSeconds(1));
        insertInventoryItem(invBefore.getId(), sample.getId(), SampleDiffTypeEnum.MISSING.getType());

        LaunchEfficiencyReportRespDTO resp = reportService.getReport(req(day));

        assertEquals(1L, resp.getStartedProcessCount());
        assertEquals(1L, resp.getCompletedProcessCount());
        assertEquals(1L, resp.getTaskRecordCount());
        assertEquals(1L, resp.getOperatorCount());
        assertEquals(0, new BigDecimal("0.0").compareTo(resp.getAvgTransferMinutes()));
        assertEquals(1L, resp.getOverdueNodeCount());
        assertEquals(1, resp.getOverdueNodes().size());
        assertEquals("NODE_OVERDUE", resp.getOverdueNodes().get(0).getNodeCode());
        assertEquals(5L, resp.getOverdueNodes().get(0).getMaxOverdueMinutes());
        assertEquals(1L, resp.getAiTaskCount());
        assertEquals(1L, resp.getAiSuccessCount());
        assertEquals(0, new BigDecimal("100.0").compareTo(resp.getAiSuccessRate()));
        assertEquals(1L, resp.getAiCallCount());
        assertEquals(1L, resp.getSampleBorrowCount());
        assertEquals(1L, resp.getInventoryCompletedCount());
        assertEquals(1L, resp.getInventoryDiffCount());
    }

    @Test
    public void testGetReport_filtersByBusinessKeyStyleNoColor_andScopesSamples() {
        LocalDate day = LocalDate.now().minusDays(5);
        LocalDateTime t = day.atTime(10, 0);
        LocalDateTime now = LocalDateTime.now();

        LaunchProcessDO p1 = insertProcess("BK-A", LaunchProcessStatusEnum.RUNNING.getStatus(), t, t);
        LaunchProcessDO p2 = insertProcess("BK-B", LaunchProcessStatusEnum.RUNNING.getStatus(), t, t);
        LaunchStyleDO s1 = insertStyle(p1.getId(), "S-100", "红");
        insertStyle(p1.getId(), "S-200", "蓝");
        LaunchStyleDO s3 = insertStyle(p2.getId(), "S-100", "黑");

        SampleDO sm1 = insertSample("SY-F1", s1.getId(), p1.getId(),
                SampleStatusEnum.BORROWED.getStatus(), now.minusDays(1));
        SampleDO sm2 = insertSample("SY-F2", s3.getId(), p2.getId(),
                SampleStatusEnum.BORROWED.getStatus(), now.minusDays(1));
        insertFlow(sm1.getId(), SampleActionEnum.BORROW.getAction(), t);
        insertFlow(sm2.getId(), SampleActionEnum.BORROW.getAction(), t);

        SampleInventoryDO inv1 = insertInventory("INV-F1",
                SampleInventoryStatusEnum.COMPLETED.getStatus(), t);
        insertInventoryItem(inv1.getId(), sm1.getId(), SampleDiffTypeEnum.LOCATION_DIFF.getType());
        insertInventoryItem(inv1.getId(), sm2.getId(), SampleDiffTypeEnum.MISSING.getType());
        SampleInventoryDO inv2 = insertInventory("INV-F2",
                SampleInventoryStatusEnum.COMPLETED.getStatus(), t);
        insertInventoryItem(inv2.getId(), sm2.getId(), SampleDiffTypeEnum.MISSING.getType());

        LaunchEfficiencyReportReqDTO byBusinessKey = req(day);
        byBusinessKey.setBusinessKey("BK-A");
        LaunchEfficiencyReportRespDTO resp1 = reportService.getReport(byBusinessKey);
        assertEquals(2L, resp1.getStyleCount());
        assertEquals(1L, resp1.getSampleBorrowCount());
        assertEquals(1L, resp1.getSampleOverdueCount());
        assertEquals(1L, resp1.getInventoryCompletedCount());
        assertEquals(1L, resp1.getInventoryDiffCount());

        LaunchEfficiencyReportReqDTO byStyleNo = req(day);
        byStyleNo.setStyleNo("s-100");
        LaunchEfficiencyReportRespDTO resp2 = reportService.getReport(byStyleNo);
        assertEquals(2L, resp2.getStyleCount());
        assertEquals(2L, resp2.getSampleBorrowCount());
        assertEquals(2L, resp2.getSampleOverdueCount());
        assertEquals(2L, resp2.getInventoryCompletedCount());
        assertEquals(3L, resp2.getInventoryDiffCount());

        LaunchEfficiencyReportReqDTO byStyleAndColor = req(day);
        byStyleAndColor.setStyleNo("s-100");
        byStyleAndColor.setColor("红");
        LaunchEfficiencyReportRespDTO resp3 = reportService.getReport(byStyleAndColor);
        assertEquals(1L, resp3.getStyleCount());
        assertEquals(1L, resp3.getSampleBorrowCount());
        assertEquals(1L, resp3.getSampleOverdueCount());
        assertEquals(1L, resp3.getInventoryCompletedCount());
        assertEquals(1L, resp3.getInventoryDiffCount());
    }

    @Test
    public void testGetReport_overdueNodesGroupedAndTop10Limited() {
        LocalDate day = LocalDate.now().minusDays(6);
        LocalDateTime end = day.atStartOfDay().plusDays(1);
        LocalDateTime t = day.atTime(8, 0);

        LaunchProcessDO p1 = insertProcess("BK-OV1", LaunchProcessStatusEnum.RUNNING.getStatus(), t, t);
        LaunchProcessDO p2 = insertProcess("BK-OV2", LaunchProcessStatusEnum.RUNNING.getStatus(), t, t);
        insertPlan(p1.getId(), "COPY_REVIEW", day.atTime(8, 0));
        insertPlan(p2.getId(), "COPY_REVIEW", day.atTime(10, 0));
        for (int i = 1; i <= 9; i++) {
            insertPlan(p1.getId(), String.format("N%02d", i), day.atTime(20, 0));
        }
        insertPlan(p2.getId(), "N10", day.atTime(21, 0));
        insertPlan(p2.getId(), "BOUNDARY", end);

        LaunchEfficiencyReportRespDTO resp = reportService.getReport(req(day));

        assertEquals(12L, resp.getOverdueNodeCount());
        assertEquals(10, resp.getOverdueNodes().size());
        LaunchEfficiencyOverdueNodeDTO top1 = resp.getOverdueNodes().get(0);
        assertEquals("COPY_REVIEW", top1.getNodeCode());
        assertEquals(2L, top1.getOverdueCount());
        assertEquals(960L, top1.getMaxOverdueMinutes());
        for (int i = 1; i < resp.getOverdueNodes().size(); i++) {
            LaunchEfficiencyOverdueNodeDTO node = resp.getOverdueNodes().get(i);
            assertEquals(String.format("N%02d", i), node.getNodeCode());
            assertEquals(1L, node.getOverdueCount());
            assertEquals(240L, node.getMaxOverdueMinutes());
        }
        assertTrue(resp.getOverdueNodes().stream().noneMatch(node -> "N10".equals(node.getNodeCode())));
    }

    @Test
    public void testGetReport_todayAndFutureUseNowAsOverdueCutoff() {
        LocalDateTime now = LocalDateTime.now();
        LaunchProcessDO process = insertProcess("BK-NOW", LaunchProcessStatusEnum.RUNNING.getStatus(),
                now.minusDays(1), now.minusDays(1));
        insertPlan(process.getId(), "PAST_NODE", now.minusHours(2));
        insertPlan(process.getId(), "FUTURE_NODE", now.plusHours(2));

        LaunchEfficiencyReportRespDTO today = reportService.getReport(req(LocalDate.now()));
        assertEquals(1L, today.getOverdueNodeCount());
        assertEquals("PAST_NODE", today.getOverdueNodes().get(0).getNodeCode());
        assertTrue(today.getOverdueNodes().get(0).getMaxOverdueMinutes() >= 120L);
        assertTrue(today.getOverdueNodes().get(0).getMaxOverdueMinutes() <= 122L);

        LaunchEfficiencyReportRespDTO future = reportService.getReport(req(LocalDate.now().plusDays(1)));
        assertEquals(1L, future.getOverdueNodeCount());
        assertEquals("PAST_NODE", future.getOverdueNodes().get(0).getNodeCode());
    }

    @Test
    public void testGetReport_emptyAndDefaultDate() {
        LocalDate day = LocalDate.now().minusDays(7);

        LaunchEfficiencyReportRespDTO empty = reportService.getReport(req(day));

        assertEquals(day, empty.getReportDate());
        assertEquals(0L, empty.getStartedProcessCount());
        assertEquals(0L, empty.getCompletedProcessCount());
        assertEquals(0L, empty.getStyleCount());
        assertEquals(0L, empty.getTaskRecordCount());
        assertEquals(0L, empty.getOperatorCount());
        assertEquals(0, new BigDecimal("0.0").compareTo(empty.getAvgTransferMinutes()));
        assertEquals(0L, empty.getOverdueNodeCount());
        assertTrue(empty.getOverdueNodes().isEmpty());
        assertEquals(0L, empty.getAiTaskCount());
        assertEquals(0, new BigDecimal("0.0").compareTo(empty.getAiSuccessRate()));
        assertEquals(0L, empty.getAiCallCount());
        assertEquals(0L, empty.getSampleBorrowCount());
        assertEquals(0L, empty.getSampleOverdueCount());
        assertEquals(0L, empty.getInventoryCompletedCount());
        assertEquals(0L, empty.getInventoryDiffCount());

        LaunchEfficiencyReportRespDTO defaultDate = reportService.getReport(new LaunchEfficiencyReportReqDTO());
        assertEquals(LocalDate.now(), defaultDate.getReportDate());
    }

    @Test
    public void testGetReport_aiCallsAttributedByTaskProcessAndExcludeNullTask() {
        LocalDate day = LocalDate.now().minusDays(8);
        LocalDateTime t = day.atTime(11, 0);

        LaunchProcessDO p1 = insertProcess("BK-AI1", LaunchProcessStatusEnum.RUNNING.getStatus(), t, t);
        LaunchProcessDO p2 = insertProcess("BK-AI2", LaunchProcessStatusEnum.RUNNING.getStatus(), t, t);
        AiGenerationTaskDO t1 = insertAiTask(p1.getId(), AiGenerationStatusEnum.SUCCEEDED.getStatus(), t);
        AiGenerationTaskDO t2 = insertAiTask(p2.getId(), AiGenerationStatusEnum.SUCCEEDED.getStatus(), t);

        insertCall(t1.getId(), AiGenerationCallDO.STATUS_SUCCEEDED, t);
        insertCall(t1.getId(), AiGenerationCallDO.STATUS_FAILED, t);
        insertCall(t2.getId(), AiGenerationCallDO.STATUS_SUCCEEDED, t);
        insertCall(null, AiGenerationCallDO.STATUS_SUCCEEDED, t);

        LaunchEfficiencyReportReqDTO byProcess = req(day);
        byProcess.setBusinessKey("BK-AI1");
        LaunchEfficiencyReportRespDTO resp = reportService.getReport(byProcess);

        assertEquals(1L, resp.getAiTaskCount());
        assertEquals(1L, resp.getAiSuccessCount());
        assertEquals(2L, resp.getAiCallCount());
        assertEquals(1L, resp.getAiCallSuccessCount());
        assertEquals(1L, resp.getAiCallFailedCount());
    }

    @Test
    public void testGetReport_singleRecordHasZeroAverageTransferMinutes() {
        LocalDate day = LocalDate.now().minusDays(9);
        LocalDateTime t = day.atTime(9, 0);
        LaunchProcessDO process = insertProcess("BK-ONE", LaunchProcessStatusEnum.RUNNING.getStatus(), t, t);
        insertRecord(process.getId(), "NODE_A", 10L, t);

        LaunchEfficiencyReportRespDTO resp = reportService.getReport(req(day));

        assertEquals(1L, resp.getTaskRecordCount());
        assertEquals(1L, resp.getOperatorCount());
        assertEquals(0, new BigDecimal("0.0").compareTo(resp.getAvgTransferMinutes()));
    }

}
