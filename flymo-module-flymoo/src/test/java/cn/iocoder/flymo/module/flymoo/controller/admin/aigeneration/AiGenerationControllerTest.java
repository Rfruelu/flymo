package cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration;

import cn.iocoder.flymo.framework.common.pojo.CommonResult;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationCallRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationCandidateReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationCandidateRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationCapabilityRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationCreateReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationPlanCallSummaryRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationPlanCreateReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationPlanItemRetryReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationPlanRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationRefineReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationRetryReqDTO;
import cn.iocoder.flymo.module.flymoo.enums.AiGenerationStatusEnum;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.AiGenerationCandidateService;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.AiGenerationPlanService;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.AiGenerationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link AiGenerationController} 的单元测试：参数透传 + CommonResult 包装
 */
@ExtendWith(MockitoExtension.class)
public class AiGenerationControllerTest {

    @InjectMocks
    private AiGenerationController controller;

    @Mock
    private AiGenerationService aiGenerationService;

    @Mock
    private AiGenerationPlanService aiGenerationPlanService;

    @Mock
    private AiGenerationCandidateService aiGenerationCandidateService;

    private AiGenerationRespDTO resp(Long id, Integer status) {
        AiGenerationRespDTO resp = new AiGenerationRespDTO();
        resp.setId(id);
        resp.setProcessId(100L);
        resp.setNodeCode("IMAGE_GENERATION");
        resp.setStatus(status);
        return resp;
    }

    @Test
    public void testCreateTask_returnsIdImmediately() {
        AiGenerationCreateReqDTO req = new AiGenerationCreateReqDTO();
        req.setRequestId("req-1");
        when(aiGenerationService.createTask(req)).thenReturn(500L);

        CommonResult<Long> result = controller.createTask(req);

        assertEquals(0, result.getCode());
        assertEquals(500L, result.getData());
    }

    @Test
    public void testGetTask() {
        when(aiGenerationService.getTask(500L))
                .thenReturn(resp(500L, AiGenerationStatusEnum.SUCCEEDED.getStatus()));

        CommonResult<AiGenerationRespDTO> result = controller.getTask(500L);

        assertEquals(0, result.getCode());
        assertEquals(500L, result.getData().getId());
        assertEquals(AiGenerationStatusEnum.SUCCEEDED.getStatus(), result.getData().getStatus());
    }

    @Test
    public void testGetTaskList() {
        when(aiGenerationService.getTaskList(100L, "IMAGE_GENERATION"))
                .thenReturn(List.of(resp(501L, AiGenerationStatusEnum.PENDING.getStatus()),
                        resp(500L, AiGenerationStatusEnum.FAILED.getStatus())));

        CommonResult<List<AiGenerationRespDTO>> result = controller.getTaskList(100L, "IMAGE_GENERATION");

        assertEquals(0, result.getCode());
        assertEquals(2, result.getData().size());
        assertEquals(501L, result.getData().get(0).getId());
    }

    @Test
    public void testRefreshTask() {
        when(aiGenerationService.refreshTask(500L))
                .thenReturn(resp(500L, AiGenerationStatusEnum.RUNNING.getStatus()));

        CommonResult<AiGenerationRespDTO> result = controller.refreshTask(500L);

        assertEquals(0, result.getCode());
        assertEquals(AiGenerationStatusEnum.RUNNING.getStatus(), result.getData().getStatus());
    }

    @Test
    public void testRetryTask() {
        AiGenerationRetryReqDTO req = new AiGenerationRetryReqDTO();
        req.setId(500L);
        req.setModelId(88L);

        CommonResult<Boolean> result = controller.retryTask(req);

        assertEquals(0, result.getCode());
        assertTrue(result.getData());
        verify(aiGenerationService).retryTask(req);
    }

    @Test
    public void testCancelTask() {
        CommonResult<Boolean> result = controller.cancelTask(500L);

        assertEquals(0, result.getCode());
        assertTrue(result.getData());
        verify(aiGenerationService).cancelTask(500L);
    }

    @Test
    public void testGetTaskCalls_returnsLedgerSnapshots() {
        AiGenerationCallRespDTO call = new AiGenerationCallRespDTO();
        call.setId(1L);
        call.setTaskId(500L);
        call.setRequestSnapshot("{\"prompt\":\"p\"}");
        when(aiGenerationService.getTaskCalls(500L)).thenReturn(List.of(call));

        CommonResult<List<AiGenerationCallRespDTO>> result = controller.getTaskCalls(500L);

        assertEquals(0, result.getCode());
        assertEquals(1, result.getData().size());
        assertEquals(500L, result.getData().get(0).getTaskId());
        verify(aiGenerationService).getTaskCalls(500L);
    }

    @Test
    public void testPreviewPlan_delegatesAndWraps() {
        AiGenerationPlanCreateReqDTO req = new AiGenerationPlanCreateReqDTO();
        req.setRequestId("plan-1");
        AiGenerationPlanRespDTO resp = new AiGenerationPlanRespDTO();
        resp.setId(700L);
        resp.setStatus("PENDING_APPROVAL");
        when(aiGenerationPlanService.preview(req)).thenReturn(resp);

        CommonResult<AiGenerationPlanRespDTO> result = controller.previewPlan(req);

        assertEquals(0, result.getCode());
        assertEquals(700L, result.getData().getId());
        verify(aiGenerationPlanService).preview(req);
    }

    @Test
    public void testGetPlan() {
        AiGenerationPlanRespDTO resp = new AiGenerationPlanRespDTO();
        resp.setId(700L);
        resp.setStatus("APPROVED");
        when(aiGenerationPlanService.getPlan(700L)).thenReturn(resp);

        CommonResult<AiGenerationPlanRespDTO> result = controller.getPlan(700L);

        assertEquals(0, result.getCode());
        assertEquals("APPROVED", result.getData().getStatus());
    }

    @Test
    public void testApprovePlanAndCancelPlan() {
        when(aiGenerationPlanService.approve(700L)).thenReturn(true);
        when(aiGenerationPlanService.cancel(700L)).thenReturn(true);

        assertTrue(controller.approvePlan(700L).getData());
        assertTrue(controller.cancelPlan(700L).getData());

        verify(aiGenerationPlanService).approve(700L);
        verify(aiGenerationPlanService).cancel(700L);
    }

    @Test
    public void testRetryPlanItem() {
        AiGenerationPlanItemRetryReqDTO req = new AiGenerationPlanItemRetryReqDTO();
        req.setPlanItemId(701L);
        req.setConfirmedUnknownBilling(true);
        req.setConfirmReason("confirmed");
        when(aiGenerationPlanService.retryItem(req)).thenReturn(true);

        CommonResult<Boolean> result = controller.retryPlanItem(req);

        assertEquals(0, result.getCode());
        assertTrue(result.getData());
        verify(aiGenerationPlanService).retryItem(req);
    }

    @Test
    public void testGetCandidateList_returnsLineage() {
        AiGenerationCandidateRespDTO candidate = new AiGenerationCandidateRespDTO();
        candidate.setId(900L);
        candidate.setTaskId(500L);
        candidate.setSourceType(2);
        candidate.setSelectStatus(1);
        when(aiGenerationCandidateService.getCandidateList(500L)).thenReturn(List.of(candidate));

        CommonResult<List<AiGenerationCandidateRespDTO>> result = controller.getCandidateList(500L);

        assertEquals(0, result.getCode());
        assertEquals(1, result.getData().size());
        assertEquals(900L, result.getData().get(0).getId());
        verify(aiGenerationCandidateService).getCandidateList(500L);
    }

    @Test
    public void testSelectDiscardAndRefineCandidate_delegate() {
        AiGenerationCandidateReqDTO req = new AiGenerationCandidateReqDTO();
        req.setTaskId(500L);
        req.setCandidateId(900L);
        AiGenerationCandidateRespDTO selected = new AiGenerationCandidateRespDTO();
        selected.setId(900L);
        selected.setSelectStatus(1);
        when(aiGenerationCandidateService.select(500L, 900L)).thenReturn(selected);
        when(aiGenerationCandidateService.discard(500L, 900L)).thenReturn(true);

        CommonResult<AiGenerationCandidateRespDTO> selectedResult = controller.selectCandidate(req);
        CommonResult<Boolean> discardResult = controller.discardCandidate(req);

        assertEquals(0, selectedResult.getCode());
        assertEquals(1, selectedResult.getData().getSelectStatus());
        assertTrue(discardResult.getData());

        AiGenerationRefineReqDTO refineReq = new AiGenerationRefineReqDTO();
        refineReq.setTaskId(500L);
        refineReq.setMaterialId(800L);
        AiGenerationCandidateRespDTO refined = new AiGenerationCandidateRespDTO();
        refined.setId(901L);
        refined.setSourceType(3);
        when(aiGenerationCandidateService.addRefined(500L, 800L)).thenReturn(refined);

        CommonResult<AiGenerationCandidateRespDTO> refineResult = controller.addRefinedCandidate(refineReq);

        assertEquals(0, refineResult.getCode());
        assertEquals(3, refineResult.getData().getSourceType());
        verify(aiGenerationCandidateService).select(500L, 900L);
        verify(aiGenerationCandidateService).discard(500L, 900L);
        verify(aiGenerationCandidateService).addRefined(500L, 800L);
    }

    @Test
    public void testWriteBackSelected_delegates() {
        when(aiGenerationCandidateService.writeBack(500L)).thenReturn(true);

        CommonResult<Boolean> result = controller.writeBackSelected(500L);

        assertEquals(0, result.getCode());
        assertTrue(result.getData());
        verify(aiGenerationCandidateService).writeBack(500L);
    }

    @Test
    public void testSecondApproveRetryFailedAndPlanCalls_delegate() {
        when(aiGenerationPlanService.secondApprove(700L)).thenReturn(true);
        when(aiGenerationPlanService.retryFailed(700L)).thenReturn(2);
        AiGenerationPlanCallSummaryRespDTO summary = new AiGenerationPlanCallSummaryRespDTO();
        summary.setPlanId(700L);
        summary.setTotalCalls(3);
        when(aiGenerationPlanService.getPlanCalls(700L)).thenReturn(summary);

        CommonResult<Boolean> approveResult = controller.secondApprovePlan(700L);
        CommonResult<Integer> retryResult = controller.retryPlanFailed(700L);
        CommonResult<AiGenerationPlanCallSummaryRespDTO> callsResult = controller.getPlanCalls(700L);

        assertTrue(approveResult.getData());
        assertEquals(2, retryResult.getData());
        assertEquals(700L, callsResult.getData().getPlanId());
        assertEquals(3, callsResult.getData().getTotalCalls());
        verify(aiGenerationPlanService).secondApprove(700L);
        verify(aiGenerationPlanService).retryFailed(700L);
        verify(aiGenerationPlanService).getPlanCalls(700L);
    }

    @Test
    public void testGetCapability_passesModelIdAndWraps() {
        AiGenerationCapabilityRespDTO cap = new AiGenerationCapabilityRespDTO();
        cap.setMaxCount(10);
        cap.setMaxFactor(4);
        cap.setUpscaleEnabled(true);
        when(aiGenerationService.getCapability(66L)).thenReturn(cap);

        CommonResult<AiGenerationCapabilityRespDTO> result = controller.getCapability(66L);

        assertEquals(0, result.getCode());
        assertEquals(10, result.getData().getMaxCount());
        assertTrue(result.getData().getUpscaleEnabled());
        verify(aiGenerationService).getCapability(66L);
    }

}