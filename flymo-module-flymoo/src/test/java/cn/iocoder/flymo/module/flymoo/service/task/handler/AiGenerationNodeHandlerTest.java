package cn.iocoder.flymo.module.flymoo.service.task.handler;

import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.CompleteTaskReqDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationCandidateDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationCandidateMapper;
import cn.iocoder.flymo.module.flymoo.enums.AiCandidateSelectStatusEnum;
import cn.iocoder.flymo.module.flymoo.enums.AiCandidateSourceEnum;
import cn.iocoder.flymo.module.flymoo.enums.NodeCodeConstants;
import cn.iocoder.flymo.module.flymoo.enums.NodeDecisionConstants;
import org.flowable.engine.RuntimeService;
import org.flowable.task.api.Task;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Set;

import static cn.iocoder.flymo.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_CANDIDATE_NOT_SELECTED;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.TASK_DECISION_INVALID;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

/**
 * {@link AiGenerationNodeHandler} 的单元测试（031：未选用结果不能推进节点）
 */
public class AiGenerationNodeHandlerTest {

    private static final String PROCESS_INSTANCE_ID = "pi-1";
    private static final String NODE_CODE = NodeCodeConstants.IMAGE_GENERATION;

    private final AiGenerationNodeHandler handler = new AiGenerationNodeHandler();

    private AiGenerationCandidateMapper candidateMapper;

    private RuntimeService runtimeService;

    @BeforeEach
    public void setUp() {
        candidateMapper = mock(AiGenerationCandidateMapper.class);
        runtimeService = mock(RuntimeService.class);
        ReflectionTestUtils.setField(handler, "candidateMapper", candidateMapper);
        ReflectionTestUtils.setField(handler, "runtimeService", runtimeService);
    }

    private Task mockTask() {
        Task task = mock(Task.class);
        when(task.getProcessInstanceId()).thenReturn(PROCESS_INSTANCE_ID);
        when(task.getFormKey()).thenReturn(NODE_CODE);
        when(task.getTaskDefinitionKey()).thenReturn(NODE_CODE);
        return task;
    }

    private CompleteTaskReqDTO approve() {
        CompleteTaskReqDTO req = new CompleteTaskReqDTO();
        req.setDecision(NodeDecisionConstants.APPROVE);
        return req;
    }

    private AiGenerationCandidateDO candidate(Long taskId, Long styleId, Long planId, Long planItemId,
                                              Integer selectStatus) {
        return AiGenerationCandidateDO.builder()
                .id(taskId * 10 + (planItemId == null ? 0 : planItemId))
                .taskId(taskId).processId(100L).nodeCode(NODE_CODE).styleId(styleId)
                .planId(planId).planItemId(planItemId)
                .sourceType(AiCandidateSourceEnum.GENERATED.getSourceType())
                .selectStatus(selectStatus).build();
    }

    @Test
    public void testSupportedNodeCodes_alignsWithFrontendAiCreateNodes() {
        Set<String> codes = handler.supportedNodeCodes();
        assertTrue(codes.containsAll(Set.of(
                "STILL_IMAGE_COLOR_CORRECTION", "IMAGE_GENERATION", "STILL_PHOTO_RESHOOT",
                "IMAGE_GENERATION_AFTER_L1", "VIDEO_PRODUCTION")));
        assertEquals(5, codes.size());
    }

    @Test
    public void testValidate_approveWithUnselectedCandidates_rejected() {
        when(runtimeService.getVariable(PROCESS_INSTANCE_ID, NodeCodeConstants.VAR_PROCESS_ID)).thenReturn(100L);
        when(candidateMapper.selectListByProcessAndNode(100L, NODE_CODE))
                .thenReturn(List.of(candidate(1L, 7L, null, null, AiCandidateSelectStatusEnum.CANDIDATE.getStatus())));

        assertServiceException(() -> handler.validate(1L, mockTask(), approve()), AI_CANDIDATE_NOT_SELECTED);
    }

    @Test
    public void testValidate_approveWithSelectedCandidate_passes() {
        when(runtimeService.getVariable(PROCESS_INSTANCE_ID, NodeCodeConstants.VAR_PROCESS_ID)).thenReturn(100L);
        when(candidateMapper.selectListByProcessAndNode(100L, NODE_CODE))
                .thenReturn(List.of(
                        candidate(1L, 7L, null, null, AiCandidateSelectStatusEnum.CANDIDATE.getStatus()),
                        candidate(1L, 7L, null, null, AiCandidateSelectStatusEnum.SELECTED.getStatus())));

        assertDoesNotThrow(() -> handler.validate(1L, mockTask(), approve()));
    }

    @Test
    public void testValidate_approveLegacyTaskWithoutCandidates_passes() {
        when(runtimeService.getVariable(PROCESS_INSTANCE_ID, NodeCodeConstants.VAR_PROCESS_ID)).thenReturn(100L);
        when(candidateMapper.selectListByProcessAndNode(100L, NODE_CODE)).thenReturn(List.of());

        assertDoesNotThrow(() -> handler.validate(1L, mockTask(), approve()));
    }

    @Test
    public void testValidate_approveLatestTaskUnselected_blockedEvenIfOldBatchSelected() {
        when(runtimeService.getVariable(PROCESS_INSTANCE_ID, NodeCodeConstants.VAR_PROCESS_ID)).thenReturn(100L);
        when(candidateMapper.selectListByProcessAndNode(100L, NODE_CODE))
                .thenReturn(List.of(
                        candidate(1L, 7L, null, null, AiCandidateSelectStatusEnum.SELECTED.getStatus()),
                        candidate(2L, 7L, null, null, AiCandidateSelectStatusEnum.CANDIDATE.getStatus())));

        assertServiceException(() -> handler.validate(1L, mockTask(), approve()), AI_CANDIDATE_NOT_SELECTED);
    }

    @Test
    public void testValidate_returnDecisionNotBlocked() {
        CompleteTaskReqDTO req = new CompleteTaskReqDTO();
        req.setDecision(NodeDecisionConstants.RETURN_IMAGE_GENERATION);

        assertDoesNotThrow(() -> handler.validate(1L, mockTask(), req));
        verifyNoInteractions(candidateMapper);
    }

    @Test
    public void testValidate_invalidDecisionStillRejected() {
        CompleteTaskReqDTO req = new CompleteTaskReqDTO();
        req.setDecision("WHATEVER");

        assertServiceException(() -> handler.validate(1L, mockTask(), req), TASK_DECISION_INVALID);
    }

    @Test
    public void testValidate_styleGroups_eachGroupNeedsSelected() {
        when(runtimeService.getVariable(PROCESS_INSTANCE_ID, NodeCodeConstants.VAR_PROCESS_ID)).thenReturn(100L);
        when(candidateMapper.selectListByProcessAndNode(100L, NODE_CODE))
                .thenReturn(List.of(
                        candidate(1L, 7L, null, null, AiCandidateSelectStatusEnum.SELECTED.getStatus()),
                        candidate(2L, 8L, null, null, AiCandidateSelectStatusEnum.CANDIDATE.getStatus())));

        assertServiceException(() -> handler.validate(1L, mockTask(), approve()), AI_CANDIDATE_NOT_SELECTED);
    }

    @Test
    public void testValidate_planItemGroups_eachPlanItemNeedsSelected() {
        when(runtimeService.getVariable(PROCESS_INSTANCE_ID, NodeCodeConstants.VAR_PROCESS_ID)).thenReturn(100L);
        when(candidateMapper.selectListByProcessAndNode(100L, NODE_CODE))
                .thenReturn(List.of(
                        candidate(1L, 7L, 50L, 501L, AiCandidateSelectStatusEnum.SELECTED.getStatus()),
                        candidate(2L, 7L, 50L, 502L, AiCandidateSelectStatusEnum.CANDIDATE.getStatus())));

        assertServiceException(() -> handler.validate(1L, mockTask(), approve()), AI_CANDIDATE_NOT_SELECTED);

        when(candidateMapper.selectListByProcessAndNode(100L, NODE_CODE))
                .thenReturn(List.of(
                        candidate(1L, 7L, 50L, 501L, AiCandidateSelectStatusEnum.SELECTED.getStatus()),
                        candidate(2L, 7L, 50L, 502L, AiCandidateSelectStatusEnum.SELECTED.getStatus())));
        assertDoesNotThrow(() -> handler.validate(1L, mockTask(), approve()));
    }

}
