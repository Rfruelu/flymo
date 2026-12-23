package cn.iocoder.flymo.module.flymoo.service.ledger;

import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.flymo.module.flymoo.controller.admin.ledger.vo.LaunchLedgerPageReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.ledger.vo.LaunchLedgerRespDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationTaskDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.process.LaunchProcessDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.style.LaunchStyleDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchNodeOutputDO;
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
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.task.api.Task;
import org.flowable.task.api.TaskQuery;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * {@link LaunchLedgerServiceImpl} 的单元测试：只读聚合口径、空数据/异常流程、冲突提示、权限无关的过滤分页
 */
public class LaunchLedgerServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private LaunchLedgerServiceImpl ledgerService;

    @Mock
    private TaskService flowableTaskService;
    @Mock
    private RuntimeService runtimeService;
    @Mock
    private LaunchProcessMapper processMapper;
    @Mock
    private LaunchStyleMapper styleMapper;
    @Mock
    private LaunchTaskRecordMapper recordMapper;
    @Mock
    private LaunchNodePlanMapper nodePlanMapper;
    @Mock
    private LaunchNodeOutputMapper nodeOutputMapper;
    @Mock
    private AiGenerationTaskMapper aiTaskMapper;

    @Mock
    private TaskQuery taskQuery;

    private void mockEmptyAggregates(List<LaunchProcessDO> processes, List<LaunchStyleDO> styles) {
        lenient().when(processMapper.selectListForLedger(any(), any(), any(), any(), any())).thenReturn(processes);
        lenient().when(styleMapper.selectListByProcessIds(any())).thenReturn(styles);
        lenient().when(nodePlanMapper.selectListByProcessIds(any())).thenReturn(List.of());
        lenient().when(recordMapper.selectListByProcessIds(any())).thenReturn(List.of());
        lenient().when(nodeOutputMapper.selectListByProcessIds(any())).thenReturn(List.of());
        lenient().when(aiTaskMapper.selectListByProcessIds(any())).thenReturn(List.of());
    }

    private void mockActiveTasks(List<Task> tasks) {
        when(flowableTaskService.createTaskQuery()).thenReturn(taskQuery);
        lenient().when(taskQuery.processDefinitionKey(anyString())).thenReturn(taskQuery);
        lenient().when(taskQuery.active()).thenReturn(taskQuery);
        when(taskQuery.list()).thenReturn(tasks);
    }

    private LaunchProcessDO process(Long id, String businessKey, Integer status, String processInstanceId) {
        LaunchProcessDO process = LaunchProcessDO.builder()
                .id(id)
                .businessKey(businessKey)
                .developYear("2026")
                .season("夏")
                .mainPlatform("TAOBAO")
                .keyStyle(true)
                .status(status)
                .build();
        process.setProcessInstanceId(processInstanceId);
        process.setCreateTime(LocalDateTime.now().minusDays(1));
        return process;
    }

    private LaunchStyleDO style(Long id, Long processId, String styleNo, String color, int sort) {
        return LaunchStyleDO.builder()
                .id(id).processId(processId).styleNo(styleNo).styleName("连衣裙").color(color).sort(sort)
                .build();
    }

    private Task activeTask(String id, String processInstanceId, String nodeCode, String nodeName,
                            String assignee, LocalDateTime createTime) {
        Task task = mock(Task.class);
        when(task.getId()).thenReturn(id);
        when(task.getProcessInstanceId()).thenReturn(processInstanceId);
        when(task.getFormKey()).thenReturn(nodeCode);
        when(task.getName()).thenReturn(nodeName);
        when(task.getAssignee()).thenReturn(assignee);
        when(task.getCreateTime()).thenReturn(Date.from(createTime.atZone(ZoneId.systemDefault()).toInstant()));
        return task;
    }

    private LaunchLedgerPageReqDTO allReq() {
        LaunchLedgerPageReqDTO req = new LaunchLedgerPageReqDTO();
        req.setPageNo(1);
        req.setPageSize(10);
        return req;
    }

    @Test
    public void testGetLedgerPage_emptyProcesses_returnsEmptyWithoutQueryingFlowable() {
        when(processMapper.selectListForLedger(any(), any(), any(), any(), any())).thenReturn(List.of());

        PageResult<LaunchLedgerRespDTO> page = ledgerService.getLedgerPage(allReq());

        assertEquals(0, page.getTotal());
        assertTrue(page.getList().isEmpty());
        verify(flowableTaskService, never()).createTaskQuery();
    }

    @Test
    public void testGetLedgerPage_aggregatesStyleRow_matchesTaskCaliber() {
        LaunchProcessDO p1 = process(100L, "BK-1", LaunchProcessStatusEnum.RUNNING.getStatus(), "pi-1");
        LaunchStyleDO s1 = style(11L, 100L, "S001", "红", 1);
        LaunchStyleDO s2 = style(12L, 100L, "S002", "蓝", 2);
        mockEmptyAggregates(List.of(p1), List.of(s1, s2));

        LocalDateTime now = LocalDateTime.now();
        Task t1 = activeTask("task-1", "pi-1", NodeCodeConstants.IMAGE_GENERATION, "AI图片生成", "8",
                now.minusMinutes(95));
        Task t2 = activeTask("task-2", "pi-1", NodeCodeConstants.COPY_REVIEW, "文案审核", "9",
                now.minusMinutes(5));
        mockActiveTasks(List.of(t2, t1));

        when(nodePlanMapper.selectListByProcessIds(any())).thenReturn(List.of(
                LaunchNodePlanDO.builder().id(1L).processId(100L)
                        .nodeCode(NodeCodeConstants.IMAGE_GENERATION).planEndTime(now.minusMinutes(30)).build(),
                LaunchNodePlanDO.builder().id(2L).processId(100L)
                        .nodeCode(NodeCodeConstants.COPY_REVIEW).planEndTime(now.plusHours(1)).build()));
        when(recordMapper.selectListByProcessIds(any())).thenReturn(List.of(
                LaunchTaskRecordDO.builder().id(1L).processId(100L).nodeCode(NodeCodeConstants.COPY_REVIEW)
                        .operatorId(3L).decision(NodeDecisionConstants.RETURN_COPY_OUTPUT).comment("文案不行").build(),
                LaunchTaskRecordDO.builder().id(2L).processId(100L).nodeCode(NodeCodeConstants.COPY_REVIEW)
                        .operatorId(3L).decision(NodeDecisionConstants.APPROVE).comment("ok").build(),
                LaunchTaskRecordDO.builder().id(3L).processId(100L).nodeCode(NodeCodeConstants.SAMPLE_DELIVERY)
                        .operatorId(4L).decision(NodeDecisionConstants.APPROVE)
                        .formData(Map.of("externalOrderNo", "EXT-9")).build()));
        when(nodeOutputMapper.selectListByProcessIds(any())).thenReturn(List.of(
                LaunchNodeOutputDO.builder().id(1L).processId(100L).styleId(11L).nodeCode("COPY_OUTPUT").build(),
                LaunchNodeOutputDO.builder().id(2L).processId(100L).styleId(11L).nodeCode("COPY_OUTPUT").build(),
                LaunchNodeOutputDO.builder().id(3L).processId(100L).styleId(0L).nodeCode("COPY_OUTPUT").build()));
        when(aiTaskMapper.selectListByProcessIds(any())).thenReturn(List.of(
                AiGenerationTaskDO.builder().id(501L).processId(100L).nodeCode(NodeCodeConstants.IMAGE_GENERATION)
                        .styleId(11L).genType(AiGenTypeEnum.IMAGE.getType())
                        .status(AiGenerationStatusEnum.RUNNING.getStatus()).build(),
                AiGenerationTaskDO.builder().id(502L).processId(100L).nodeCode(NodeCodeConstants.VIDEO_PRODUCTION)
                        .styleId(0L).genType(AiGenTypeEnum.VIDEO.getType())
                        .status(AiGenerationStatusEnum.FAILED.getStatus()).errorMsg("provider timeout").build(),
                AiGenerationTaskDO.builder().id(503L).processId(100L).nodeCode(NodeCodeConstants.IMAGE_GENERATION)
                        .styleId(12L).genType(AiGenTypeEnum.IMAGE.getType())
                        .status(AiGenerationStatusEnum.SUCCEEDED.getStatus()).build()));

        PageResult<LaunchLedgerRespDTO> page = ledgerService.getLedgerPage(allReq());

        assertEquals(2, page.getTotal());
        LaunchLedgerRespDTO row = page.getList().get(0);
        assertEquals(100L, row.getProcessId());
        assertEquals("BK-1", row.getBusinessKey());
        assertEquals(11L, row.getStyleId());
        assertEquals("S001", row.getStyleNo());
        assertEquals("红", row.getColor());
        assertEquals("进行中", row.getProcessStatusName());
        // 主任务取最早创建：与任务中心口径一致（formKey/name/assignee/计划/逾期）
        assertEquals("task-1", row.getCurrentTaskId());
        assertEquals(NodeCodeConstants.IMAGE_GENERATION, row.getCurrentNodeCode());
        assertEquals("AI图片生成", row.getCurrentNodeName());
        assertEquals(8L, row.getAssigneeId());
        assertTrue(row.getOverdue());
        assertNotNull(row.getPlanEndTime());
        assertTrue(row.getStayMinutes() >= 95);
        assertFalse(row.getFrozen());
        assertEquals(2, row.getActiveTasks().size());
        assertEquals("task-2", row.getActiveTasks().get(1).getTaskId());
        // 最近驳回取最后一条非 APPROVE
        assertNotNull(row.getLastReject());
        assertEquals(NodeCodeConstants.COPY_REVIEW, row.getLastReject().getNodeCode());
        assertEquals(NodeDecisionConstants.RETURN_COPY_OUTPUT, row.getLastReject().getDecision());
        assertEquals("文案不行", row.getLastReject().getComment());
        assertEquals(3L, row.getLastReject().getOperatorId());
        assertEquals("EXT-9", row.getExternalOrderNo());
        // 款式 11 关联自己 + 流程级 AI 任务，不关联款式 12
        assertEquals(2, row.getAiTaskCount());
        assertEquals(1, row.getAiRunningCount());
        assertEquals(1, row.getAiFailedCount());
        assertEquals(2, row.getOutputCount());
        assertEquals(2, row.getAiTasks().size());
        // AI 任务按 id 倒序展示：最新 502（流程级视频失败），其次 501（本款图片生成中）
        assertEquals("视频", row.getAiTasks().get(0).getGenTypeName());
        assertEquals("已失败", row.getAiTasks().get(0).getStatusName());
        assertEquals("provider timeout", row.getAiTasks().get(0).getErrorMsg());
        assertEquals("图片", row.getAiTasks().get(1).getGenTypeName());
        assertEquals("生成中", row.getAiTasks().get(1).getStatusName());
        // 第二行：款式 12，关联自身 SUCCEEDED + 流程级 FAILED（共 2 条）
        LaunchLedgerRespDTO second = page.getList().get(1);
        assertEquals(12L, second.getStyleId());
        assertEquals(2, second.getAiTaskCount());
        assertEquals(0, second.getAiRunningCount());
        assertEquals(1, second.getAiFailedCount());
        assertEquals(503L, second.getAiTasks().get(0).getId());
        assertEquals("已成功", second.getAiTasks().get(0).getStatusName());
        assertEquals(502L, second.getAiTasks().get(1).getId());
        assertEquals("已失败", second.getAiTasks().get(1).getStatusName());
        assertEquals(0, second.getOutputCount());
    }

    @Test
    public void testGetLedgerPage_placeholderRowWhenNoStyles_andTerminatedAbnormalSafe() {
        LaunchProcessDO p1 = process(100L, "BK-EMPTY", LaunchProcessStatusEnum.TERMINATED.getStatus(), "pi-1");
        mockEmptyAggregates(List.of(p1), List.of());
        mockActiveTasks(List.of());
        when(aiTaskMapper.selectListByProcessIds(any())).thenReturn(List.of(
                AiGenerationTaskDO.builder().id(601L).processId(100L).nodeCode(NodeCodeConstants.IMAGE_GENERATION)
                        .styleId(0L).genType(AiGenTypeEnum.IMAGE.getType())
                        .status(AiGenerationStatusEnum.PENDING.getStatus()).build()));

        PageResult<LaunchLedgerRespDTO> page = ledgerService.getLedgerPage(allReq());

        assertEquals(1, page.getTotal());
        LaunchLedgerRespDTO row = page.getList().get(0);
        assertEquals(100L, row.getProcessId());
        assertEquals(0L, row.getStyleId());
        assertEquals("", row.getStyleNo());
        assertNull(row.getCurrentTaskId());
        assertNull(row.getCurrentNodeCode());
        assertNull(row.getAssigneeId());
        assertNull(row.getStayMinutes());
        assertFalse(row.getOverdue());
        assertFalse(row.getFrozen());
        assertTrue(row.getActiveTasks().isEmpty());
        assertEquals("已终止", row.getProcessStatusName());
        assertFalse(row.getConflict());
        assertEquals(1, row.getAiTaskCount());
        assertEquals(1, row.getAiRunningCount());
    }

    @Test
    public void testGetLedgerPage_conflictAcrossRunningProcesses_onlyRunningFlagged() {
        LaunchProcessDO running1 = process(100L, "BK-A", LaunchProcessStatusEnum.RUNNING.getStatus(), "pi-1");
        LaunchProcessDO running2 = process(200L, "BK-B", LaunchProcessStatusEnum.RUNNING.getStatus(), "pi-2");
        LaunchProcessDO completed = process(300L, "BK-C", LaunchProcessStatusEnum.COMPLETED.getStatus(), "pi-3");
        LaunchStyleDO s1 = style(11L, 100L, "S001", "红", 1);
        LaunchStyleDO s2 = style(12L, 200L, "S001", "红", 1);
        LaunchStyleDO s3 = style(13L, 300L, "S001", "红", 1);
        mockEmptyAggregates(List.of(running1, running2, completed), List.of(s1, s2, s3));
        mockActiveTasks(List.of());

        PageResult<LaunchLedgerRespDTO> page = ledgerService.getLedgerPage(allReq());

        assertEquals(3, page.getTotal());
        LaunchLedgerRespDTO completedRow = page.getList().get(0);
        assertEquals(300L, completedRow.getProcessId());
        assertFalse(completedRow.getConflict());

        LaunchLedgerRespDTO runningRow2 = page.getList().get(1);
        assertEquals(200L, runningRow2.getProcessId());
        assertTrue(runningRow2.getConflict());
        assertEquals(List.of(100L, 200L), runningRow2.getConflictProcessIds());
        assertEquals(List.of("BK-A", "BK-B"), runningRow2.getConflictBusinessKeys());
        assertNotNull(runningRow2.getConflictMessage());
        assertTrue(runningRow2.getConflictMessage().contains("2 个进行中流程"));

        LaunchLedgerPageReqDTO conflictReq = allReq();
        conflictReq.setConflictOnly(true);
        PageResult<LaunchLedgerRespDTO> conflictPage = ledgerService.getLedgerPage(conflictReq);
        assertEquals(2, conflictPage.getTotal());
        assertTrue(conflictPage.getList().stream().allMatch(LaunchLedgerRespDTO::getConflict));
        assertEquals(Set.of(100L, 200L), conflictPage.getList().stream()
                .map(LaunchLedgerRespDTO::getProcessId).collect(java.util.stream.Collectors.toSet()));
    }

    @Test
    public void testGetLedgerPage_frozenLaunchNode_readsVideoReviewApproved() {
        LaunchProcessDO p1 = process(100L, "BK-1", LaunchProcessStatusEnum.RUNNING.getStatus(), "pi-1");
        LaunchProcessDO p2 = process(200L, "BK-2", LaunchProcessStatusEnum.RUNNING.getStatus(), "pi-2");
        mockEmptyAggregates(List.of(p1, p2), List.of(style(11L, 100L, "S001", "红", 1),
                style(12L, 200L, "S002", "蓝", 1)));
        LocalDateTime now = LocalDateTime.now();
        mockActiveTasks(List.of(
                activeTask("task-1", "pi-1", NodeCodeConstants.PRODUCT_LAUNCH, "商品上新", "7", now.minusMinutes(10)),
                activeTask("task-2", "pi-2", NodeCodeConstants.MANUAL_PRODUCT_LAUNCH, "手动商品上新", "8", now.minusMinutes(10))));
        when(runtimeService.getVariable("pi-1", "videoReviewApproved")).thenReturn(Boolean.FALSE);
        when(runtimeService.getVariable("pi-2", "videoReviewApproved")).thenReturn(Boolean.TRUE);

        PageResult<LaunchLedgerRespDTO> page = ledgerService.getLedgerPage(allReq());

        LaunchLedgerRespDTO row2 = page.getList().get(0);
        assertEquals(200L, row2.getProcessId());
        assertFalse(row2.getFrozen());
        LaunchLedgerRespDTO row1 = page.getList().get(1);
        assertEquals(100L, row1.getProcessId());
        assertTrue(row1.getFrozen());
        assertTrue(row1.getActiveTasks().get(0).getFrozen());
    }

    @Test
    public void testGetLedgerPage_filtersAndPagination() {
        LaunchProcessDO p1 = process(100L, "BK-1", LaunchProcessStatusEnum.RUNNING.getStatus(), "pi-1");
        LaunchStyleDO s1 = style(11L, 100L, "S001", "红", 1);
        LaunchStyleDO s2 = style(12L, 100L, "S002", "蓝", 2);
        LaunchStyleDO s3 = style(13L, 100L, "S003", "红", 3);
        mockEmptyAggregates(List.of(p1), List.of(s1, s2, s3));
        LocalDateTime now = LocalDateTime.now();
        mockActiveTasks(List.of(activeTask("task-1", "pi-1", NodeCodeConstants.STYLING_PLAN_OUTPUT,
                "搭配方案输出", "5", now.minusMinutes(20))));
        when(nodePlanMapper.selectListByProcessIds(any())).thenReturn(List.of(
                LaunchNodePlanDO.builder().id(1L).processId(100L)
                        .nodeCode(NodeCodeConstants.STYLING_PLAN_OUTPUT).planEndTime(now.minusMinutes(1)).build()));

        LaunchLedgerPageReqDTO styleReq = allReq();
        styleReq.setStyleNo("s001");
        PageResult<LaunchLedgerRespDTO> stylePage = ledgerService.getLedgerPage(styleReq);
        assertEquals(1, stylePage.getTotal());
        assertEquals(11L, stylePage.getList().get(0).getStyleId());

        LaunchLedgerPageReqDTO colorReq = allReq();
        colorReq.setColor("红");
        assertEquals(2, ledgerService.getLedgerPage(colorReq).getTotal());

        LaunchLedgerPageReqDTO nodeReq = allReq();
        nodeReq.setNodeCode(NodeCodeConstants.STYLING_PLAN_OUTPUT);
        assertEquals(3, ledgerService.getLedgerPage(nodeReq).getTotal());
        LaunchLedgerPageReqDTO wrongNodeReq = allReq();
        wrongNodeReq.setNodeCode(NodeCodeConstants.VIDEO_REVIEW);
        assertEquals(0, ledgerService.getLedgerPage(wrongNodeReq).getTotal());

        LaunchLedgerPageReqDTO overdueReq = allReq();
        overdueReq.setOnlyOverdue(true);
        assertEquals(3, ledgerService.getLedgerPage(overdueReq).getTotal());

        LaunchLedgerPageReqDTO allPageReq = allReq();
        allPageReq.setPageSize(-1);
        assertEquals(3, ledgerService.getLedgerPage(allPageReq).getList().size());

        LaunchLedgerPageReqDTO page2Req = allReq();
        page2Req.setPageNo(2);
        page2Req.setPageSize(2);
        PageResult<LaunchLedgerRespDTO> page2 = ledgerService.getLedgerPage(page2Req);
        assertEquals(3, page2.getTotal());
        assertEquals(1, page2.getList().size());
        assertEquals(13L, page2.getList().get(0).getStyleId());
    }

}
