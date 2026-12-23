package cn.iocoder.flymo.module.flymoo.service.aigeneration;

import cn.iocoder.flymo.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenParamsDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationCreateReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationPlanCreateReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationPlanItemReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationPlanCallSummaryRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationPlanItemRetryReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationPlanMatrixDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationPlanRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationRetryReqDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationCallDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationPlanDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationPlanItemDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationTaskDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationCallMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationPlanItemMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationPlanMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationTaskMapper;
import cn.iocoder.flymo.module.flymoo.enums.AiGenTypeEnum;
import cn.iocoder.flymo.module.flymoo.enums.AiGenerationStatusEnum;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import static cn.iocoder.flymo.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link AiGenerationPlanServiceImpl} 的单元测试（H2）：预览不建任务、审批幂等、取消与条目选择性重跑。
 */
@Import({AiGenerationPlanServiceImpl.class, AiGenerationCallServiceImpl.class})
@ImportAutoConfiguration(TransactionAutoConfiguration.class)
public class AiGenerationPlanServiceImplTest extends BaseDbUnitTest {

    @Resource
    private AiGenerationPlanServiceImpl planService;

    @Resource
    private AiGenerationPlanMapper planMapper;

    @Resource
    private AiGenerationPlanItemMapper planItemMapper;

    @Resource
    private AiGenerationTaskMapper taskMapper;

    @Resource
    private AiGenerationCallMapper callMapper;

    @MockitoBean
    private AiGenerationService aiGenerationService;

    private final AtomicLong taskIdSeq = new AtomicLong(5000L);

    @BeforeEach
    public void setUp() {
        taskIdSeq.set(5000L);
        lenient().when(aiGenerationService.prepareCreateRequest(any())).thenAnswer(invocation -> {
            AiGenerationCreateReqDTO req = invocation.getArgument(0);
            boolean template = req.getPromptId() != null && req.getPromptId() > 0;
            return AiPromptSnapshot.builder()
                    .promptId(template ? req.getPromptId() : 0L)
                    .templateCode(template ? "TPL" + req.getPromptId() : "")
                    .version(template ? 1 : 0)
                    .variables(req.getPromptVariables() == null
                            ? new java.util.LinkedHashMap<>() : new java.util.LinkedHashMap<>(req.getPromptVariables()))
                    .negativePrompt(template ? "blurry" : "")
                    .promptSnapshot("snap:" + req.getPrompt())
                    .build();
        });
        lenient().when(aiGenerationService.createPlanTask(any(), anyLong(), anyLong(), any()))
                .thenAnswer(invocation -> taskIdSeq.incrementAndGet());
    }

    private AiGenParamsDTO imageParams(String tier) {
        AiGenParamsDTO params = new AiGenParamsDTO();
        params.setSizeTier(tier);
        params.setRatio("1:1");
        params.setCount(1);
        return params;
    }

    private AiGenerationPlanCreateReqDTO previewReq(String requestId) {
        AiGenerationPlanCreateReqDTO req = new AiGenerationPlanCreateReqDTO();
        req.setRequestId(requestId);
        req.setProcessId(100L);
        req.setNodeCode("IMAGE_GENERATION");
        req.setStyleId(7L);
        req.setGenType(AiGenTypeEnum.IMAGE.getType());
        req.setModelId(66L);
        req.setParams(imageParams("1K"));
        req.setPromptId(12L);
        req.setRefMaterialIds(List.of(11L));
        return req;
    }

    private AiGenerationPlanItemReqDTO itemReq(String label, String tier, String prompt) {
        AiGenerationPlanItemReqDTO item = new AiGenerationPlanItemReqDTO();
        item.setLabel(label);
        item.setParams(imageParams(tier));
        item.setPrompt(prompt);
        item.setRefMaterialIds(List.of(21L, 22L));
        return item;
    }

    private Long previewWithTwoItems(String requestId) {
        AiGenerationPlanCreateReqDTO req = previewReq(requestId);
        req.setItems(List.of(itemReq("条目A", "1K", "prompt A"), itemReq("条目B", "2K", "prompt B")));
        return planService.preview(req).getId();
    }

    private AiGenerationTaskDO insertTask(Long planId, Long planItemId, Integer status) {
        AiGenerationTaskDO task = AiGenerationTaskDO.builder()
                .processId(100L).nodeCode("IMAGE_GENERATION").styleId(7L)
                .genType(AiGenTypeEnum.IMAGE.getType()).modelId(66L)
                .params(imageParams("1K")).refMaterialIds(List.of(11L))
                .promptId(0L).promptSnapshot("snap").requestId("req-" + System.nanoTime())
                .externalTaskId("").status(status)
                .errorMsg(AiGenerationStatusEnum.FAILED.getStatus().equals(status) ? "boom" : "")
                .retryCount(0)
                .planId(planId).planItemId(planItemId)
                .build();
        taskMapper.insert(task);
        return task;
    }

    // ========== preview ==========

    @Test
    public void testPreview_persistsPendingPlanAndItems_noTasksCalls() {
        AiGenerationPlanCreateReqDTO req = previewReq("plan-1");
        req.setItems(List.of(itemReq("条目A", "1K", "prompt A"), itemReq("条目B", "2K", "prompt B")));

        AiGenerationPlanRespDTO resp = planService.preview(req);

        assertNotNull(resp.getId());
        assertEquals("PENDING_APPROVAL", resp.getStatus());
        assertEquals(2, resp.getItems().size());
        assertEquals("条目A", resp.getItems().get(0).getLabel());
        assertEquals(0, resp.getItems().get(0).getItemIndex());
        assertEquals("条目B", resp.getItems().get(1).getLabel());
        assertEquals(1, resp.getItems().get(1).getItemIndex());
        assertEquals("snap:prompt A", resp.getItems().get(0).getPromptSnapshot());
        assertEquals(List.of(21L, 22L), resp.getItems().get(0).getRefMaterialIds());
        assertEquals(7L, resp.getItems().get(0).getStyleId());
        assertEquals(AiGenTypeEnum.IMAGE.getType(), resp.getItems().get(0).getGenType());
        assertEquals(66L, resp.getItems().get(0).getModelId());
        assertNotNull(resp.getItems().get(0).getRequestFingerprint());
        assertEquals(0L, resp.getItems().get(0).getTaskId());
        assertNull(resp.getItems().get(0).getTaskStatus());

        assertEquals(1L, planMapper.selectCount());
        assertEquals(2L, planItemMapper.selectCount());
        assertEquals(0L, taskMapper.selectCount());
        verify(aiGenerationService, never()).createPlanTask(any(), anyLong(), anyLong(), any());
        verify(aiGenerationService, never()).createTask(any());
    }

    @Test
    public void testPreview_sameRequestIdIdempotent_noDuplicatePlanOrItems() {
        AiGenerationPlanRespDTO first = planService.preview(previewReq("plan-idem"));

        AiGenerationPlanRespDTO second = planService.preview(previewReq("plan-idem"));

        assertEquals(first.getId(), second.getId());
        assertEquals(1, second.getItems().size());
        assertEquals(1L, planMapper.selectCount());
        assertEquals(1L, planItemMapper.selectCount());
        verify(aiGenerationService, times(1)).prepareCreateRequest(any());
    }

    @Test
    public void testPreview_emptyItemsFallsBackToSingleItemFromTopLevel() {
        AiGenerationPlanCreateReqDTO req = previewReq("plan-single");
        req.setPrompt("top prompt");

        AiGenerationPlanRespDTO resp = planService.preview(req);

        assertEquals(1, resp.getItems().size());
        assertEquals("条目1", resp.getItems().get(0).getLabel());
        assertEquals("top prompt", resp.getItems().get(0).getPrompt());
        assertEquals("snap:top prompt", resp.getItems().get(0).getPromptSnapshot());
        assertEquals(7L, resp.getItems().get(0).getStyleId());
        assertEquals(12L, resp.getItems().get(0).getPromptId());
    }

    // ========== approve ==========

    @Test
    public void testApprove_setsApprovedAndCreatesTaskPerItem() {
        Long planId = previewWithTwoItems("plan-approve");
        List<AiGenerationPlanItemDO> items = planItemMapper.selectListByPlanId(planId);

        assertTrue(planService.approve(planId));

        AiGenerationPlanDO plan = planMapper.selectById(planId);
        assertEquals(AiGenerationPlanDO.STATUS_APPROVED, plan.getStatus());
        assertNotNull(plan.getApprovedAt());
        assertNotNull(plan.getApprovedBy());

        ArgumentCaptor<AiGenerationCreateReqDTO> reqCaptor = ArgumentCaptor.forClass(AiGenerationCreateReqDTO.class);
        verify(aiGenerationService, times(2)).createPlanTask(reqCaptor.capture(), eq(planId), anyLong(), any());
        List<AiGenerationCreateReqDTO> createReqs = reqCaptor.getAllValues();
        assertEquals("plan:" + planId + ":item:" + items.get(0).getId(), createReqs.get(0).getRequestId());
        assertEquals("plan:" + planId + ":item:" + items.get(1).getId(), createReqs.get(1).getRequestId());
        assertEquals("snap:prompt A", createReqs.get(0).getPrompt());
        assertEquals("snap:prompt B", createReqs.get(1).getPrompt());
        assertEquals(List.of(21L, 22L), createReqs.get(0).getRefMaterialIds());

        List<AiGenerationPlanItemDO> updated = planItemMapper.selectListByPlanId(planId);
        assertTrue(updated.get(0).getTaskId() > 0);
        assertTrue(updated.get(1).getTaskId() > 0);
        assertNotEquals(updated.get(0).getTaskId(), updated.get(1).getTaskId());
    }

    @Test
    public void testApprove_repeatedIsIdempotent_noDuplicateTasks() {
        Long planId = previewWithTwoItems("plan-approve-twice");

        assertTrue(planService.approve(planId));
        assertTrue(planService.approve(planId));

        verify(aiGenerationService, times(2)).createPlanTask(any(AiGenerationCreateReqDTO.class),
                anyLong(), anyLong(), any());
    }

    @Test
    public void testApprove_rejectsCanceledPlan() {
        Long planId = previewWithTwoItems("plan-canceled");
        assertTrue(planService.cancel(planId));

        assertServiceException(() -> planService.approve(planId), AI_PLAN_STATUS_INVALID);
        verify(aiGenerationService, never()).createPlanTask(any(), anyLong(), anyLong(), any());
    }

    @Test
    public void testApprove_missingPlanThrows() {
        assertServiceException(() -> planService.approve(999999L), AI_PLAN_NOT_EXISTS);
    }

    // ========== cancel ==========

    @Test
    public void testCancel_pendingPlan_toCanceled_idempotent() {
        Long planId = previewWithTwoItems("plan-cancel");

        assertTrue(planService.cancel(planId));
        assertEquals(AiGenerationPlanDO.STATUS_CANCELED, planMapper.selectById(planId).getStatus());
        assertTrue(planService.cancel(planId));
    }

    @Test
    public void testCancel_approvedPlanRejected() {
        Long planId = previewWithTwoItems("plan-cancel-approved");
        planService.approve(planId);

        assertServiceException(() -> planService.cancel(planId), AI_PLAN_STATUS_INVALID);
        assertEquals(AiGenerationPlanDO.STATUS_APPROVED, planMapper.selectById(planId).getStatus());
    }

    // ========== getPlan ==========

    @Test
    public void testGetPlan_enrichesItemTaskStatusAndError() {
        Long planId = previewWithTwoItems("plan-get");
        List<AiGenerationPlanItemDO> items = planItemMapper.selectListByPlanId(planId);
        AiGenerationTaskDO task0 = insertTask(planId, items.get(0).getId(), AiGenerationStatusEnum.FAILED.getStatus());
        planItemMapper.updateTaskId(items.get(0).getId(), task0.getId());

        AiGenerationPlanRespDTO resp = planService.getPlan(planId);

        assertEquals(2, resp.getItems().size());
        assertEquals(AiGenerationStatusEnum.FAILED.getStatus(), resp.getItems().get(0).getTaskStatus());
        assertEquals("boom", resp.getItems().get(0).getTaskErrorMsg());
        assertNull(resp.getItems().get(1).getTaskStatus());
    }

    @Test
    public void testGetPlan_missingThrows() {
        assertServiceException(() -> planService.getPlan(123456L), AI_PLAN_NOT_EXISTS);
    }

    // ========== retryItem ==========

    private AiGenerationPlanItemRetryReqDTO retryReq(Long planItemId) {
        AiGenerationPlanItemRetryReqDTO req = new AiGenerationPlanItemRetryReqDTO();
        req.setPlanItemId(planItemId);
        return req;
    }

    @Test
    public void testRetryItem_failedTaskCallsRetryTaskDirectly() {
        Long planId = previewWithTwoItems("plan-retry-failed");
        planService.approve(planId);
        List<AiGenerationPlanItemDO> items = planItemMapper.selectListByPlanId(planId);
        AiGenerationTaskDO task0 = insertTask(planId, items.get(0).getId(), AiGenerationStatusEnum.FAILED.getStatus());
        planItemMapper.updateTaskId(items.get(0).getId(), task0.getId());

        assertTrue(planService.retryItem(retryReq(items.get(0).getId())));

        ArgumentCaptor<AiGenerationRetryReqDTO> captor = ArgumentCaptor.forClass(AiGenerationRetryReqDTO.class);
        verify(aiGenerationService).retryTask(captor.capture());
        assertEquals(task0.getId(), captor.getValue().getId());
        // 仅重跑选中条目，不创建其他条目任务
        verify(aiGenerationService, times(2)).createPlanTask(any(), anyLong(), anyLong(), any());
    }

    @Test
    public void testRetryItem_unknownRequiresConfirmAndReason() {
        Long planId = previewWithTwoItems("plan-retry-unknown");
        planService.approve(planId);
        List<AiGenerationPlanItemDO> items = planItemMapper.selectListByPlanId(planId);
        AiGenerationTaskDO task = insertTask(planId, items.get(0).getId(),
                AiGenerationStatusEnum.OUTCOME_UNKNOWN.getStatus());
        planItemMapper.updateTaskId(items.get(0).getId(), task.getId());

        assertServiceException(() -> planService.retryItem(retryReq(items.get(0).getId())),
                AI_RETRY_CONFIRM_REQUIRED);
        AiGenerationPlanItemRetryReqDTO confirmedNoReason = retryReq(items.get(0).getId());
        confirmedNoReason.setConfirmedUnknownBilling(true);
        assertServiceException(() -> planService.retryItem(confirmedNoReason), AI_RETRY_CONFIRM_REQUIRED);
        verify(aiGenerationService, never()).retryTask(any());

        AiGenerationPlanItemRetryReqDTO ok = retryReq(items.get(0).getId());
        ok.setConfirmedUnknownBilling(true);
        ok.setConfirmReason("人工确认重复计费风险");
        assertTrue(planService.retryItem(ok));

        ArgumentCaptor<AiGenerationRetryReqDTO> captor = ArgumentCaptor.forClass(AiGenerationRetryReqDTO.class);
        verify(aiGenerationService).retryTask(captor.capture());
        assertEquals(task.getId(), captor.getValue().getId());
        assertTrue(captor.getValue().getConfirmedUnknownBilling());
        assertEquals("人工确认重复计费风险", captor.getValue().getConfirmReason());
    }

    @Test
    public void testRetryItem_succeededRequiresOverwriteConfirm_thenCreatesNewTask() {
        Long planId = previewWithTwoItems("plan-retry-overwrite");
        planService.approve(planId);
        List<AiGenerationPlanItemDO> items = planItemMapper.selectListByPlanId(planId);
        AiGenerationTaskDO task = insertTask(planId, items.get(0).getId(),
                AiGenerationStatusEnum.SUCCEEDED.getStatus());
        planItemMapper.updateTaskId(items.get(0).getId(), task.getId());
        reset(aiGenerationService);
        when(aiGenerationService.prepareCreateRequest(any())).thenReturn(AiPromptSnapshot.manual("snap"));
        when(aiGenerationService.createPlanTask(any(), anyLong(), anyLong(), any()))
                .thenReturn(8888L);

        assertServiceException(() -> planService.retryItem(retryReq(items.get(0).getId())),
                AI_PLAN_OVERWRITE_CONFIRM_REQUIRED);

        AiGenerationPlanItemRetryReqDTO ok = retryReq(items.get(0).getId());
        ok.setConfirmedOverwrite(true);
        assertTrue(planService.retryItem(ok));

        ArgumentCaptor<AiGenerationCreateReqDTO> captor = ArgumentCaptor.forClass(AiGenerationCreateReqDTO.class);
        ArgumentCaptor<AiPromptSnapshot> snapshotCaptor = ArgumentCaptor.forClass(AiPromptSnapshot.class);
        verify(aiGenerationService).createPlanTask(captor.capture(), eq(planId), eq(items.get(0).getId()),
                snapshotCaptor.capture());
        assertEquals("snap:prompt A", snapshotCaptor.getValue().getPromptSnapshot());
        assertEquals(12L, snapshotCaptor.getValue().getPromptId());
        assertEquals("plan:" + planId + ":item:" + items.get(0).getId() + ":r2", captor.getValue().getRequestId());
        assertEquals(8888L, planItemMapper.selectById(items.get(0).getId()).getTaskId());
        assertEquals(items.get(1).getTaskId(), planItemMapper.selectById(items.get(1).getId()).getTaskId());
    }

    @Test
    public void testRetryItem_runningOrPendingTaskRejected() {
        for (Integer status : List.of(AiGenerationStatusEnum.PENDING.getStatus(),
                AiGenerationStatusEnum.RUNNING.getStatus(), AiGenerationStatusEnum.CANCELED.getStatus())) {
            Long planId = previewWithTwoItems("plan-retry-" + status);
            planService.approve(planId);
            List<AiGenerationPlanItemDO> items = planItemMapper.selectListByPlanId(planId);
            AiGenerationTaskDO task = insertTask(planId, items.get(0).getId(), status);
            planItemMapper.updateTaskId(items.get(0).getId(), task.getId());

            assertServiceException(() -> planService.retryItem(retryReq(items.get(0).getId())),
                    AI_TASK_STATUS_INVALID);
        }
    }

    @Test
    public void testRetryItem_planNotApprovedRejected() {
        Long planId = previewWithTwoItems("plan-retry-unapproved");
        List<AiGenerationPlanItemDO> items = planItemMapper.selectListByPlanId(planId);
        AiGenerationTaskDO task = insertTask(planId, items.get(0).getId(), AiGenerationStatusEnum.FAILED.getStatus());
        planItemMapper.updateTaskId(items.get(0).getId(), task.getId());

        assertServiceException(() -> planService.retryItem(retryReq(items.get(0).getId())),
                AI_PLAN_STATUS_INVALID);
    }

    @Test
    public void testRetryItem_missingItemThrows() {
        assertServiceException(() -> planService.retryItem(retryReq(999999L)), AI_PLAN_ITEM_NOT_EXISTS);
    }


    // ========== matrix / quota / secondary approval ==========

    private AiGenerationPlanMatrixDTO.Value matrixValue(String value, String label, String prompt) {
        AiGenerationPlanMatrixDTO.Value v = new AiGenerationPlanMatrixDTO.Value();
        v.setValue(value);
        v.setLabel(label);
        v.setPrompt(prompt);
        return v;
    }

    private AiGenerationPlanMatrixDTO.Dimension matrixDim(String dimension, String label,
                                                         AiGenerationPlanMatrixDTO.Value... values) {
        AiGenerationPlanMatrixDTO.Dimension d = new AiGenerationPlanMatrixDTO.Dimension();
        d.setDimension(dimension);
        d.setLabel(label);
        d.setValues(List.of(values));
        return d;
    }

    private AiGenerationPlanMatrixDTO matrix(AiGenerationPlanMatrixDTO.Dimension... dims) {
        AiGenerationPlanMatrixDTO m = new AiGenerationPlanMatrixDTO();
        m.setDimensions(List.of(dims));
        return m;
    }

    @Test
    public void testPreview_matrixExpandsCartesianProductWithParamsAndPromptFragments() {
        AiGenerationPlanCreateReqDTO req = previewReq("plan-matrix");
        req.setPromptId(0L);
        req.setPrompt("基础提示词");
        AiGenerationPlanMatrixDTO.Value red = matrixValue("red", "红", "红色布料");
        AiGenerationPlanMatrixDTO.Value blue = matrixValue("blue", "蓝", "蓝色布料");
        AiGenerationPlanMatrixDTO.Value studio = matrixValue("studio", "棚拍", null);
        AiGenerationPlanMatrixDTO.Value street = matrixValue("street", "街拍", null);
        AiGenParamsDTO streetParams = new AiGenParamsDTO();
        streetParams.setRatio("16:9");
        street.setParams(streetParams);
        req.setMatrix(matrix(
                matrixDim("color", "颜色", red, blue),
                matrixDim("scene", "场景", studio, street)));

        AiGenerationPlanRespDTO resp = planService.preview(req);

        assertEquals(4, resp.getItems().size());
        assertEquals(4, resp.getItemCount());
        assertEquals(8, resp.getApprovalThreshold());
        assertFalse(resp.getRequiresSecondaryApproval());
        assertEquals("PENDING_APPROVAL", resp.getStatus());
        assertEquals(4L, planItemMapper.selectCount());
        assertEquals(0L, taskMapper.selectCount());
        verify(aiGenerationService, times(4)).prepareCreateRequest(any());
        verify(aiGenerationService, never()).createPlanTask(any(), anyLong(), anyLong(), any());

        // 顺序：color 外层 × scene 内层
        assertEquals(Map.of("color", "red", "scene", "studio"), resp.getItems().get(0).getMatrixValues());
        assertEquals(Map.of("color", "red", "scene", "street"), resp.getItems().get(1).getMatrixValues());
        assertEquals(Map.of("color", "blue", "scene", "studio"), resp.getItems().get(2).getMatrixValues());
        assertEquals("条目1 · 红 / 棚拍", resp.getItems().get(0).getLabel());
        assertEquals("条目1 · 蓝 / 街拍", resp.getItems().get(3).getLabel());

        // 提示词片段拼入手填提示词与快照
        assertEquals("基础提示词\n红色布料", resp.getItems().get(0).getPrompt());
        assertEquals("snap:基础提示词\n红色布料", resp.getItems().get(0).getPromptSnapshot());
        assertEquals("基础提示词\n蓝色布料", resp.getItems().get(2).getPrompt());

        // 维度取值 params 覆盖基础参数并保留未覆盖字段
        assertEquals("16:9", resp.getItems().get(1).getParams().getRatio());
        assertEquals("1K", resp.getItems().get(1).getParams().getSizeTier());
        assertEquals("1:1", resp.getItems().get(0).getParams().getRatio());

        // 矩阵配置持久化（JSON 列可读回）
        AiGenerationPlanDO persisted = planMapper.selectById(resp.getId());
        assertNotNull(persisted.getMatrix());
        assertEquals(2, persisted.getMatrix().getDimensions().size());
        assertEquals("color", persisted.getMatrix().getDimensions().get(0).getDimension());
        assertEquals(Boolean.FALSE, persisted.getRequiresSecondaryApproval());
    }

    @Test
    public void testPreview_templateModeAppendsFragmentToSnapshotKeepingTemplateMeta() {
        AiGenerationPlanCreateReqDTO req = previewReq("plan-matrix-template");
        req.setPrompt("top prompt");
        req.setMatrix(matrix(matrixDim("color", "颜色",
                matrixValue("red", "红", "红色丝绸"))));

        AiGenerationPlanRespDTO resp = planService.preview(req);

        assertEquals(1, resp.getItems().size());
        assertEquals("top prompt", resp.getItems().get(0).getPrompt());
        assertEquals("snap:top prompt\n红色丝绸", resp.getItems().get(0).getPromptSnapshot());
        assertEquals(12L, resp.getItems().get(0).getPromptId());
        assertEquals("TPL12", resp.getItems().get(0).getPromptTemplateCode());
        assertEquals(1, resp.getItems().get(0).getPromptVersion());
    }

    @Test
    public void testPreview_invalidMatrixRejectedWithoutPersistingPlan() {
        AiGenerationPlanCreateReqDTO duplicateDim = previewReq("plan-matrix-bad-dim");
        duplicateDim.setMatrix(matrix(
                matrixDim("color", "颜色", matrixValue("red", "红", null)),
                matrixDim("color", "颜色2", matrixValue("blue", "蓝", null))));
        assertServiceException(() -> planService.preview(duplicateDim), AI_PLAN_MATRIX_INVALID, "维度重复：color");
        assertEquals(0L, planMapper.selectCount());

        AiGenerationPlanCreateReqDTO duplicateValue = previewReq("plan-matrix-bad-value");
        duplicateValue.setMatrix(matrix(matrixDim("color", "颜色",
                matrixValue("red", "红", null), matrixValue("red", "红2", null))));
        assertServiceException(() -> planService.preview(duplicateValue), AI_PLAN_MATRIX_INVALID, "维度 color 的取值重复：red");

        AiGenerationPlanCreateReqDTO blankValue = previewReq("plan-matrix-blank");
        blankValue.setMatrix(matrix(matrixDim("color", "颜色", matrixValue(" ", "红", null))));
        assertServiceException(() -> planService.preview(blankValue), AI_PLAN_MATRIX_INVALID, "维度 color 存在空取值");

        AiGenerationPlanCreateReqDTO emptyValues = previewReq("plan-matrix-empty");
        AiGenerationPlanMatrixDTO.Dimension dim = new AiGenerationPlanMatrixDTO.Dimension();
        dim.setDimension("color");
        dim.setValues(List.of());
        AiGenerationPlanMatrixDTO m = new AiGenerationPlanMatrixDTO();
        m.setDimensions(List.of(dim));
        emptyValues.setMatrix(m);
        assertServiceException(() -> planService.preview(emptyValues), AI_PLAN_MATRIX_INVALID, "维度 color 的取值不能为空");
        assertEquals(0L, planMapper.selectCount());
        verify(aiGenerationService, never()).prepareCreateRequest(any());
    }

    @Test
    public void testPreview_quotaExceededRejectedWithoutPersistingPlan() {
        AiGenerationPlanCreateReqDTO req = previewReq("plan-matrix-quota");
        List<AiGenerationPlanMatrixDTO.Value> values = new ArrayList<>();
        for (int i = 0; i < 101; i++) {
            values.add(matrixValue("v" + i, "值" + i, null));
        }
        AiGenerationPlanMatrixDTO.Dimension dim = new AiGenerationPlanMatrixDTO.Dimension();
        dim.setDimension("color");
        dim.setValues(values);
        AiGenerationPlanMatrixDTO m = new AiGenerationPlanMatrixDTO();
        m.setDimensions(List.of(dim));
        req.setMatrix(m);

        assertServiceException(() -> planService.preview(req), AI_PLAN_QUOTA_EXCEEDED, 101, 100);
        assertEquals(0L, planMapper.selectCount());
        assertEquals(0L, planItemMapper.selectCount());
        verify(aiGenerationService, never()).prepareCreateRequest(any());
    }

    @Test
    public void testPreview_quotaCountsBaseItemsTimesMatrixCombinations() {
        AiGenerationPlanCreateReqDTO req = previewReq("plan-matrix-quota-base");
        List<AiGenerationPlanItemReqDTO> items = new ArrayList<>();
        for (int i = 0; i < 11; i++) {
            items.add(itemReq("条目" + i, "1K", "p" + i));
        }
        req.setItems(items);
        List<AiGenerationPlanMatrixDTO.Value> values = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            values.add(matrixValue("v" + i, "值" + i, null));
        }
        AiGenerationPlanMatrixDTO.Dimension dim = new AiGenerationPlanMatrixDTO.Dimension();
        dim.setDimension("color");
        dim.setValues(values);
        AiGenerationPlanMatrixDTO m = new AiGenerationPlanMatrixDTO();
        m.setDimensions(List.of(dim));
        req.setMatrix(m);

        assertServiceException(() -> planService.preview(req), AI_PLAN_QUOTA_EXCEEDED, 110, 100);
        assertEquals(0L, planMapper.selectCount());
    }

    @Test
    public void testApprove_overThreshold_requiresSecondaryApprovalBeforeCreatingTasks() {
        AiGenerationPlanCreateReqDTO req = previewReq("plan-secondary");
        req.setPromptId(0L);
        req.setPrompt("p");
        req.setMatrix(matrix(
                matrixDim("color", "颜色", matrixValue("r", "红", null),
                        matrixValue("g", "绿", null), matrixValue("b", "蓝", null)),
                matrixDim("scene", "场景", matrixValue("s1", "棚拍", null),
                        matrixValue("s2", "街拍", null), matrixValue("s3", "外景", null))));

        AiGenerationPlanRespDTO preview = planService.preview(req);
        assertEquals(9, preview.getItems().size());
        assertEquals(9, preview.getItemCount());
        assertEquals(8, preview.getApprovalThreshold());
        assertTrue(preview.getRequiresSecondaryApproval());
        Long planId = preview.getId();

        assertTrue(planService.approve(planId));

        AiGenerationPlanDO first = planMapper.selectById(planId);
        assertEquals(AiGenerationPlanDO.STATUS_PENDING_SECONDARY_APPROVAL, first.getStatus());
        assertNotNull(first.getApprovedBy());
        assertNotNull(first.getApprovedAt());
        assertNull(first.getSecondaryApprovedBy());
        assertNull(first.getSecondaryApprovedAt());
        verify(aiGenerationService, never()).createPlanTask(any(), anyLong(), anyLong(), any());

        assertServiceException(() -> planService.approve(planId), AI_PLAN_SECONDARY_APPROVAL_REQUIRED);
        verify(aiGenerationService, never()).createPlanTask(any(), anyLong(), anyLong(), any());

        assertTrue(planService.secondApprove(planId));

        AiGenerationPlanDO approved = planMapper.selectById(planId);
        assertEquals(AiGenerationPlanDO.STATUS_APPROVED, approved.getStatus());
        assertNotNull(approved.getSecondaryApprovedBy());
        assertNotNull(approved.getSecondaryApprovedAt());
        verify(aiGenerationService, times(9)).createPlanTask(any(), anyLong(), anyLong(), any());
        List<AiGenerationPlanItemDO> items = planItemMapper.selectListByPlanId(planId);
        assertTrue(items.stream().allMatch(item -> item.getTaskId() != null && item.getTaskId() > 0));

        // 二次审批幂等
        assertTrue(planService.secondApprove(planId));
        verify(aiGenerationService, times(9)).createPlanTask(any(), anyLong(), anyLong(), any());
    }

    @Test
    public void testCancel_pendingSecondaryApprovalPlanAllowed() {
        AiGenerationPlanCreateReqDTO req = previewReq("plan-secondary-cancel");
        req.setPromptId(0L);
        req.setPrompt("p");
        req.setMatrix(matrix(matrixDim("color", "颜色",
                matrixValue("r", "红", null), matrixValue("g", "绿", null), matrixValue("b", "蓝", null)),
                matrixDim("scene", "场景",
                        matrixValue("s1", "棚拍", null), matrixValue("s2", "街拍", null), matrixValue("s3", "外景", null))));
        Long planId = planService.preview(req).getId();
        planService.approve(planId);
        assertEquals(AiGenerationPlanDO.STATUS_PENDING_SECONDARY_APPROVAL,
                planMapper.selectById(planId).getStatus());

        assertTrue(planService.cancel(planId));

        assertEquals(AiGenerationPlanDO.STATUS_CANCELED, planMapper.selectById(planId).getStatus());
        assertServiceException(() -> planService.secondApprove(planId), AI_PLAN_STATUS_INVALID);
        verify(aiGenerationService, never()).createPlanTask(any(), anyLong(), anyLong(), any());
    }

    @Test
    public void testSecondApprove_normalPlanRejected() {
        Long planId = previewWithTwoItems("plan-secondary-normal");

        assertServiceException(() -> planService.secondApprove(planId), AI_PLAN_STATUS_INVALID);

        planService.approve(planId);
        assertTrue(planService.secondApprove(planId));
        verify(aiGenerationService, times(2)).createPlanTask(any(), anyLong(), anyLong(), any());
    }

    // ========== retryFailed ==========

    @Test
    public void testRetryFailed_onlyRetriesFailedTasks() {
        AiGenerationPlanCreateReqDTO req = previewReq("plan-retry-failed-batch");
        req.setItems(List.of(itemReq("条目A", "1K", "pa"), itemReq("条目B", "2K", "pb"),
                itemReq("条目C", "1K", "pc")));
        Long planId = planService.preview(req).getId();
        planService.approve(planId);
        List<AiGenerationPlanItemDO> items = planItemMapper.selectListByPlanId(planId);
        AiGenerationTaskDO failed = insertTask(planId, items.get(0).getId(),
                AiGenerationStatusEnum.FAILED.getStatus());
        AiGenerationTaskDO succeeded = insertTask(planId, items.get(1).getId(),
                AiGenerationStatusEnum.SUCCEEDED.getStatus());
        AiGenerationTaskDO unknown = insertTask(planId, items.get(2).getId(),
                AiGenerationStatusEnum.OUTCOME_UNKNOWN.getStatus());
        planItemMapper.updateTaskId(items.get(0).getId(), failed.getId());
        planItemMapper.updateTaskId(items.get(1).getId(), succeeded.getId());
        planItemMapper.updateTaskId(items.get(2).getId(), unknown.getId());
        reset(aiGenerationService);

        int retried = planService.retryFailed(planId);

        assertEquals(1, retried);
        ArgumentCaptor<AiGenerationRetryReqDTO> captor = ArgumentCaptor.forClass(AiGenerationRetryReqDTO.class);
        verify(aiGenerationService, times(1)).retryTask(captor.capture());
        assertEquals(failed.getId(), captor.getValue().getId());
        verify(aiGenerationService, never()).createPlanTask(any(), anyLong(), anyLong(), any());
    }

    @Test
    public void testRetryFailed_rejectsUnapprovedOrMissingPlan() {
        Long planId = previewWithTwoItems("plan-retry-failed-unapproved");
        assertServiceException(() -> planService.retryFailed(planId), AI_PLAN_STATUS_INVALID);
        assertServiceException(() -> planService.retryFailed(999999L), AI_PLAN_NOT_EXISTS);
    }

    // ========== getPlanCalls ==========

    private AiGenerationCallDO insertCall(Long planId, Long planItemId, Long taskId, int itemIndex,
                                          String callType, String status, String snapshot, String errorMsg) {
        AiGenerationCallDO call = AiGenerationCallDO.builder()
                .taskId(taskId)
                .planId(planId)
                .planItemId(planItemId)
                .attemptNo(1)
                .callType(callType)
                .itemIndex(itemIndex)
                .idempotencyKey("call-" + System.nanoTime())
                .requestFingerprint("fp")
                .status(status)
                .externalTaskId("")
                .providerPlatform("bailian")
                .providerModel("model-x")
                .sourceUrl("")
                .requestSnapshot(snapshot)
                .responseSnapshot(snapshot)
                .outputSnapshot("")
                .errorMsg(errorMsg)
                .build();
        callMapper.insert(call);
        return call;
    }

    @Test
    public void testGetPlanCalls_groupsByPlanAndItemWithSanitizedSnapshots() {
        AiGenerationPlanCreateReqDTO req = previewReq("plan-calls");
        req.setPromptId(0L);
        req.setPrompt("p");
        req.setMatrix(matrix(matrixDim("color", "颜色",
                matrixValue("red", "红", null), matrixValue("blue", "蓝", null))));
        Long planId = planService.preview(req).getId();
        planService.approve(planId);
        List<AiGenerationPlanItemDO> items = planItemMapper.selectListByPlanId(planId);
        AiGenerationTaskDO task0 = insertTask(planId, items.get(0).getId(),
                AiGenerationStatusEnum.SUCCEEDED.getStatus());
        planItemMapper.updateTaskId(items.get(0).getId(), task0.getId());
        String secretSnapshot = "{\"apiKey\":\"sk-abcdef123456\",\"Authorization\":\"Bearer abc.def\"}";
        insertCall(planId, items.get(0).getId(), task0.getId(), 0, AiGenerationCallDO.TYPE_IMAGE_GENERATION,
                AiGenerationCallDO.STATUS_SUCCEEDED, secretSnapshot, "");
        insertCall(planId, items.get(0).getId(), task0.getId(), 0, AiGenerationCallDO.TYPE_IMAGE_GENERATION,
                AiGenerationCallDO.STATUS_FAILED, "{}", "failed sk-secretvalue123");
        insertCall(planId, items.get(1).getId(), null, 1, AiGenerationCallDO.TYPE_IMAGE_GENERATION,
                AiGenerationCallDO.STATUS_OUTCOME_UNKNOWN, "{}", "timeout");

        AiGenerationPlanCallSummaryRespDTO summary = planService.getPlanCalls(planId);

        assertEquals(planId, summary.getPlanId());
        assertEquals(3, summary.getTotalCalls());
        assertEquals(0, summary.getStartedCalls());
        assertEquals(1, summary.getSucceededCalls());
        assertEquals(1, summary.getFailedCalls());
        assertEquals(1, summary.getOutcomeUnknownCalls());
        assertEquals(2, summary.getItems().size());

        AiGenerationPlanCallSummaryRespDTO.ItemSummary first = summary.getItems().get(0);
        assertEquals(items.get(0).getId(), first.getPlanItemId());
        assertEquals(0, first.getItemIndex());
        assertEquals(Map.of("color", "red"), first.getMatrixValues());
        assertEquals(task0.getId(), first.getTaskId());
        assertEquals(AiGenerationStatusEnum.SUCCEEDED.getStatus(), first.getTaskStatus());
        assertEquals(2, first.getTotalCalls());
        assertEquals(1, first.getSucceededCalls());
        assertEquals(1, first.getFailedCalls());
        String sanitized = first.getCalls().get(0).getRequestSnapshot();
        assertFalse(sanitized.contains("sk-abcdef123456"));
        assertFalse(sanitized.contains("abc.def"));
        assertTrue(sanitized.contains("sk-***"));
        assertTrue(sanitized.contains("Bearer ***"));
        assertFalse(first.getCalls().get(1).getErrorMsg().contains("sk-secretvalue123"));
        assertTrue(first.getCalls().get(1).getErrorMsg().contains("sk-***"));

        AiGenerationPlanCallSummaryRespDTO.ItemSummary second = summary.getItems().get(1);
        assertEquals(Map.of("color", "blue"), second.getMatrixValues());
        assertEquals(1, second.getTotalCalls());
        assertEquals(1, second.getOutcomeUnknownCalls());
        assertNull(second.getTaskStatus());
        assertEquals(AiGenerationCallDO.STATUS_OUTCOME_UNKNOWN, second.getCalls().get(0).getStatus());
    }

    @Test
    public void testGetPlanCalls_missingPlanThrows() {
        assertServiceException(() -> planService.getPlanCalls(999999L), AI_PLAN_NOT_EXISTS);
    }

}
