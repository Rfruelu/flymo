package cn.iocoder.flymo.module.flymoo.service.aigeneration;

import cn.iocoder.flymo.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationCandidateRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.nodeoutput.vo.NodeOutputResolveReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.nodeoutput.vo.NodeOutputResolveRespDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationCandidateDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationTaskDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.material.MaterialDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchNodeOutputDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationCandidateMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationTaskMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.material.MaterialMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchNodeOutputMapper;
import cn.iocoder.flymo.module.flymoo.enums.AiCandidateSelectStatusEnum;
import cn.iocoder.flymo.module.flymoo.enums.AiCandidateSourceEnum;
import cn.iocoder.flymo.module.flymoo.enums.AiGenTypeEnum;
import cn.iocoder.flymo.module.flymoo.enums.AiGenerationStatusEnum;
import cn.iocoder.flymo.module.flymoo.enums.MaterialTypeEnum;
import cn.iocoder.flymo.module.flymoo.service.nodeoutput.LaunchNodeOutputServiceImpl;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static cn.iocoder.flymo.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * {@link AiGenerationCandidateServiceImpl} 的单元测试（031：H2 + mock Redisson 锁）
 */
@Import({AiGenerationCandidateServiceImpl.class, LaunchNodeOutputServiceImpl.class})
@ImportAutoConfiguration(TransactionAutoConfiguration.class)
public class AiGenerationCandidateServiceImplTest extends BaseDbUnitTest {

    private static final Integer SUCCEEDED = AiGenerationStatusEnum.SUCCEEDED.getStatus();
    private static final Integer RUNNING = AiGenerationStatusEnum.RUNNING.getStatus();
    private static final Integer CANDIDATE = AiCandidateSelectStatusEnum.CANDIDATE.getStatus();
    private static final Integer SELECTED = AiCandidateSelectStatusEnum.SELECTED.getStatus();
    private static final Integer DISCARDED = AiCandidateSelectStatusEnum.DISCARDED.getStatus();
    private static final Integer GENERATED = AiCandidateSourceEnum.GENERATED.getSourceType();
    private static final Integer REFINED = AiCandidateSourceEnum.REFINED.getSourceType();
    private static final AtomicInteger REQ_SEQ = new AtomicInteger();

    @Resource
    private AiGenerationCandidateServiceImpl candidateService;

    @Resource
    private AiGenerationTaskMapper taskMapper;

    @Resource
    private AiGenerationCandidateMapper candidateMapper;

    @Resource
    private MaterialMapper materialMapper;

    @Resource
    private LaunchNodeOutputMapper nodeOutputMapper;

    @Resource
    private LaunchNodeOutputServiceImpl nodeOutputService;

    @MockitoBean
    private RedissonClient redissonClient;

    @BeforeEach
    public void stubRedisson() {
        RLock lock = mock(RLock.class);
        when(redissonClient.getLock(anyString())).thenReturn(lock);
        when(lock.isHeldByCurrentThread()).thenReturn(true);
    }

    // ========== fixtures ==========

    private AiGenerationTaskDO insertTask(Integer status, Integer genType, String nodeCode,
                                          List<Long> refMaterialIds) {
        AiGenerationTaskDO task = AiGenerationTaskDO.builder()
                .processId(100L).nodeCode(nodeCode).styleId(7L).genType(genType)
                .modelId(66L).promptId(0L).requestId("cand-req-" + REQ_SEQ.incrementAndGet())
                .externalTaskId("").status(status).errorMsg("").retryCount(0)
                .refMaterialIds(refMaterialIds).build();
        taskMapper.insert(task);
        return task;
    }

    private AiGenerationTaskDO insertImageTask(Integer status) {
        return insertTask(status, AiGenTypeEnum.IMAGE.getType(), "IMAGE_GENERATION", List.of(11L, 12L));
    }

    private AiGenerationTaskDO insertVideoTask(Integer status) {
        return insertTask(status, AiGenTypeEnum.VIDEO.getType(), "VIDEO_PRODUCTION", List.of(21L));
    }

    private MaterialDO insertMaterial(String name, String url, Integer materialType, String resolution) {
        MaterialDO material = MaterialDO.builder()
                .categoryId(1L).materialType(materialType).name(name).fileUrl(url)
                .resolution(resolution == null ? "" : resolution).source(1).build();
        materialMapper.insert(material);
        return material;
    }

    private AiGenerationCandidateDO insertCandidate(AiGenerationTaskDO task, Integer sourceType, Long materialId,
                                                    String url, Long parentCandidateId, Integer selectStatus) {
        AiGenerationCandidateDO candidate = AiGenerationCandidateDO.builder()
                .taskId(task.getId()).processId(task.getProcessId()).nodeCode(task.getNodeCode())
                .styleId(task.getStyleId()).genType(task.getGenType())
                .planId(task.getPlanId()).planItemId(task.getPlanItemId())
                .sourceType(sourceType).materialId(materialId).fileUrl(url)
                .name("name-" + materialId).resolution("768x1024")
                .parentCandidateId(parentCandidateId).selectStatus(selectStatus).build();
        candidateMapper.insert(candidate);
        return candidate;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> assetsOf(LaunchNodeOutputDO output) {
        return (List<Map<String, Object>>) output.getContent();
    }

    private static long num(Object value) {
        return ((Number) value).longValue();
    }

    // ========== list ==========

    @Test
    public void testGetCandidateList_returnsLineageForGeneratedAndRefined() {
        AiGenerationTaskDO task = insertImageTask(SUCCEEDED);
        AiGenerationCandidateDO genA = insertCandidate(task, GENERATED, 501L, "https://f/a.png", null, CANDIDATE);
        AiGenerationCandidateDO genB = insertCandidate(task, GENERATED, 502L, "https://f/b.png", null, CANDIDATE);
        AiGenerationCandidateDO refined = insertCandidate(task, REFINED, 601L, "https://f/r.png",
                genA.getId(), SELECTED);

        List<AiGenerationCandidateRespDTO> list = candidateService.getCandidateList(task.getId());

        assertEquals(3, list.size());
        AiGenerationCandidateRespDTO first = list.get(0);
        assertEquals(genA.getId(), first.getId());
        assertEquals(GENERATED, first.getSourceType());
        assertEquals(501L, first.getGeneratedMaterialId());
        assertEquals("https://f/a.png", first.getGeneratedUrl());
        assertNull(first.getRefinedMaterialId());
        assertNull(first.getRefinedUrl());
        assertEquals(List.of(11L, 12L), first.getOriginalMaterialIds());

        AiGenerationCandidateRespDTO last = list.get(2);
        assertEquals(refined.getId(), last.getId());
        assertEquals(REFINED, last.getSourceType());
        assertEquals(genA.getId(), last.getParentCandidateId());
        assertEquals(601L, last.getRefinedMaterialId());
        assertEquals("https://f/r.png", last.getRefinedUrl());
        assertEquals(501L, last.getGeneratedMaterialId());
        assertEquals("https://f/a.png", last.getGeneratedUrl());
        assertEquals(List.of(11L, 12L), last.getOriginalMaterialIds());
        assertEquals(SELECTED, last.getSelectStatus());
    }

    @Test
    public void testGetCandidateList_legacyTaskReturnsEmpty() {
        AiGenerationTaskDO task = insertImageTask(SUCCEEDED);

        assertTrue(candidateService.getCandidateList(task.getId()).isEmpty());
    }

    @Test
    public void testGetCandidateList_taskNotExists() {
        assertServiceException(() -> candidateService.getCandidateList(404L), AI_TASK_NOT_EXISTS);
    }

    // ========== select ==========

    @Test
    public void testSelect_movesSingleSelectedAndWritesBackImageWithLineage() {
        AiGenerationTaskDO task = insertImageTask(SUCCEEDED);
        AiGenerationCandidateDO candA = insertCandidate(task, GENERATED, 501L, "https://f/a.png", null, CANDIDATE);
        AiGenerationCandidateDO candB = insertCandidate(task, GENERATED, 502L, "https://f/b.png", null, CANDIDATE);

        AiGenerationCandidateRespDTO resp = candidateService.select(task.getId(), candA.getId());

        assertEquals(SELECTED, resp.getSelectStatus());
        assertEquals(0L, resp.getSelectedBy());
        assertNotNull(resp.getSelectedAt());
        assertEquals(501L, resp.getGeneratedMaterialId());
        assertEquals("https://f/a.png", resp.getGeneratedUrl());
        assertEquals(List.of(11L, 12L), resp.getOriginalMaterialIds());

        LaunchNodeOutputDO output = nodeOutputMapper.selectByUnique(100L, "IMAGE_GENERATION", 7L, "model");
        assertNotNull(output);
        assertEquals("ImageAsset[]", output.getDataType());
        assertEquals(String.valueOf(task.getId()), output.getTaskId());
        List<Map<String, Object>> assets = assetsOf(output);
        assertEquals(1, assets.size());
        Map<String, Object> asset = assets.get(0);
        assertEquals(501L, num(asset.get("materialId")));
        assertEquals("https://f/a.png", asset.get("url"));
        assertEquals(task.getId(), num(asset.get("taskId")));
        assertEquals(candA.getId(), num(asset.get("candidateId")));
        assertEquals(GENERATED.longValue(), num(asset.get("sourceType")));
        assertEquals(List.of(11, 12), ((List<?>) asset.get("originalMaterialIds")).stream()
                .map(v -> ((Number) v).intValue()).toList());
        assertEquals(501L, num(asset.get("generatedMaterialId")));
        assertEquals("https://f/a.png", asset.get("generatedUrl"));
        assertNull(asset.get("refinedMaterialId"));
        assertNull(asset.get("refinedUrl"));

        // 切换选用：旧候选回退候选态并清空操作人/时间，同键覆盖节点输出仍单资产
        AiGenerationCandidateRespDTO respB = candidateService.select(task.getId(), candB.getId());
        assertEquals(SELECTED, respB.getSelectStatus());
        AiGenerationCandidateDO loadedA = candidateMapper.selectById(candA.getId());
        assertEquals(CANDIDATE, loadedA.getSelectStatus());
        assertNull(loadedA.getSelectedBy());
        assertNull(loadedA.getSelectedAt());
        long selectedCount = candidateMapper.selectListByTaskId(task.getId()).stream()
                .filter(c -> SELECTED.equals(c.getSelectStatus())).count();
        assertEquals(1L, selectedCount);
        assertEquals(1L, nodeOutputMapper.selectCount());
        Map<String, Object> assetB = assetsOf(nodeOutputMapper.selectByUnique(
                100L, "IMAGE_GENERATION", 7L, "model")).get(0);
        assertEquals(502L, num(assetB.get("materialId")));
        assertEquals(candB.getId(), num(assetB.get("candidateId")));
    }

    @Test
    public void testSelect_sameCandidateTwice_idempotent() {
        AiGenerationTaskDO task = insertImageTask(SUCCEEDED);
        AiGenerationCandidateDO candA = insertCandidate(task, GENERATED, 501L, "https://f/a.png", null, CANDIDATE);
        insertCandidate(task, GENERATED, 502L, "https://f/b.png", null, CANDIDATE);

        AiGenerationCandidateRespDTO first = candidateService.select(task.getId(), candA.getId());
        AiGenerationCandidateRespDTO second = candidateService.select(task.getId(), candA.getId());

        assertEquals(first.getSelectedAt(), second.getSelectedAt());
        assertEquals(SELECTED, second.getSelectStatus());
        assertEquals(2L, candidateMapper.selectCount());
        assertEquals(1L, nodeOutputMapper.selectCount());
        Map<String, Object> asset = assetsOf(nodeOutputMapper.selectByUnique(
                100L, "IMAGE_GENERATION", 7L, "model")).get(0);
        assertEquals(501L, num(asset.get("materialId")));
        assertEquals(candA.getId(), num(asset.get("candidateId")));
    }

    @Test
    public void testWriteBack_idempotentBeforeAndAfterSelect() {
        AiGenerationTaskDO task = insertImageTask(SUCCEEDED);
        AiGenerationCandidateDO candA = insertCandidate(task, GENERATED, 501L, "https://f/a.png", null, CANDIDATE);

        // 未选用时不能回写
        assertServiceException(() -> candidateService.writeBack(task.getId()), AI_CANDIDATE_NOT_SELECTED);
        assertEquals(0L, nodeOutputMapper.selectCount());

        candidateService.select(task.getId(), candA.getId());
        assertTrue(candidateService.writeBack(task.getId()));
        assertTrue(candidateService.writeBack(task.getId()));

        assertEquals(1L, nodeOutputMapper.selectCount());
        List<Map<String, Object>> assets = assetsOf(nodeOutputMapper.selectByUnique(
                100L, "IMAGE_GENERATION", 7L, "model"));
        assertEquals(1, assets.size());
        assertEquals(501L, num(assets.get(0).get("materialId")));
        assertEquals(candA.getId(), num(assets.get(0).get("candidateId")));
    }

    @Test
    public void testSelect_writtenBackOutputResolvableByReviewNodeDataReference() {
        AiGenerationTaskDO task = insertTask(SUCCEEDED, AiGenTypeEnum.IMAGE.getType(),
                "IMAGE_GENERATION", List.of(11L));
        task.setStyleId(0L);
        taskMapper.updateById(task);
        AiGenerationCandidateDO candidate = insertCandidate(task, GENERATED, 501L, "https://f/a.png", null, CANDIDATE);

        candidateService.select(task.getId(), candidate.getId());

        NodeOutputResolveReqDTO req = new NodeOutputResolveReqDTO();
        req.setProcessId(100L);
        req.setSourceNodeCode("IMAGE_GENERATION");
        req.setOutputCode("model");
        req.setExpectedDataType("ImageAsset[]");
        req.setStyleScope("ALL");
        NodeOutputResolveRespDTO resp = nodeOutputService.resolve(req);

        assertEquals("ImageAsset[]", resp.getDataType());
        List<?> content = (List<?>) resp.getContent();
        assertEquals(1, content.size());
        Map<?, ?> asset = (Map<?, ?>) content.get(0);
        assertEquals("https://f/a.png", asset.get("url"));
        assertEquals(candidate.getId().longValue(), ((Number) asset.get("candidateId")).longValue());

        MaterialDO refined = insertMaterial("retouched", "https://f/refined.png",
                MaterialTypeEnum.IMAGE.getType(), "1024x1024");
        AiGenerationCandidateRespDTO refinedResp = candidateService.addRefined(task.getId(), refined.getId());

        NodeOutputResolveRespDTO afterRefine = nodeOutputService.resolve(req);
        List<?> refinedContent = (List<?>) afterRefine.getContent();
        assertEquals(1, refinedContent.size());
        Map<?, ?> refinedAsset = (Map<?, ?>) refinedContent.get(0);
        assertEquals("https://f/refined.png", refinedAsset.get("url"));
        assertEquals(refinedResp.getId().longValue(), ((Number) refinedAsset.get("candidateId")).longValue());
        assertEquals(REFINED.longValue(), ((Number) refinedAsset.get("sourceType")).longValue());
        assertEquals("https://f/refined.png", refinedAsset.get("refinedUrl"));
        assertEquals(1L, nodeOutputMapper.selectCount());
    }

    @Test
    public void testSelect_videoTaskWritesVideoOutputWithLineage() {
        AiGenerationTaskDO task = insertVideoTask(SUCCEEDED);
        AiGenerationCandidateDO cand = insertCandidate(task, GENERATED, 701L, "https://f/v.mp4", null, CANDIDATE);

        candidateService.select(task.getId(), cand.getId());

        LaunchNodeOutputDO output = nodeOutputMapper.selectByUnique(100L, "VIDEO_PRODUCTION", 7L, "videos");
        assertNotNull(output);
        assertEquals("VideoAsset[]", output.getDataType());
        assertEquals(String.valueOf(task.getId()), output.getTaskId());
        List<Map<String, Object>> assets = assetsOf(output);
        assertEquals(1, assets.size());
        Map<String, Object> asset = assets.get(0);
        assertEquals(701L, num(asset.get("materialId")));
        assertEquals("https://f/v.mp4", asset.get("url"));
        assertEquals(task.getId(), num(asset.get("taskId")));
        assertEquals(cand.getId(), num(asset.get("candidateId")));
        assertEquals(GENERATED.longValue(), num(asset.get("sourceType")));
        assertEquals(701L, num(asset.get("generatedMaterialId")));
        assertEquals("https://f/v.mp4", asset.get("generatedUrl"));
        assertEquals(List.of(21), ((List<?>) asset.get("originalMaterialIds")).stream()
                .map(v -> ((Number) v).intValue()).toList());
    }

    @Test
    public void testSelect_planTaskMergePreservesOtherPlanItems() {
        AiGenerationTaskDO task = AiGenerationTaskDO.builder()
                .processId(100L).nodeCode("IMAGE_GENERATION").styleId(7L)
                .genType(AiGenTypeEnum.IMAGE.getType()).modelId(66L).promptId(0L)
                .requestId("cand-req-" + REQ_SEQ.incrementAndGet()).externalTaskId("")
                .status(SUCCEEDED).errorMsg("").retryCount(0)
                .refMaterialIds(List.of(11L)).planId(50L).planItemId(501L).build();
        taskMapper.insert(task);
        AiGenerationCandidateDO cand = insertCandidate(task, GENERATED, 501L, "https://f/501.png", null, CANDIDATE);
        nodeOutputMapper.insert(LaunchNodeOutputDO.builder()
                .processId(100L).nodeCode("IMAGE_GENERATION").styleId(7L).outputCode("model")
                .dataType("ImageAsset[]").taskId("99")
                .content(List.of(Map.of("materialId", 999, "url", "https://f/old.png", "planItemId", 500)))
                .build());

        candidateService.select(task.getId(), cand.getId());

        LaunchNodeOutputDO output = nodeOutputMapper.selectByUnique(100L, "IMAGE_GENERATION", 7L, "model");
        assertEquals(1L, nodeOutputMapper.selectCount());
        List<Map<String, Object>> assets = assetsOf(output);
        assertEquals(2, assets.size());
        assertEquals(500L, num(assets.get(0).get("planItemId")));
        assertEquals(999L, num(assets.get(0).get("materialId")));
        Map<String, Object> newAsset = assets.get(1);
        assertEquals(501L, num(newAsset.get("planItemId")));
        assertEquals(501L, num(newAsset.get("materialId")));
        assertEquals(cand.getId(), num(newAsset.get("candidateId")));
        assertEquals(String.valueOf(task.getId()), output.getTaskId());
    }

    // ========== discard ==========

    @Test
    public void testDiscard_stateMachineAndIdempotent() {
        AiGenerationTaskDO task = insertImageTask(SUCCEEDED);
        AiGenerationCandidateDO candA = insertCandidate(task, GENERATED, 501L, "https://f/a.png", null, CANDIDATE);
        AiGenerationCandidateDO candB = insertCandidate(task, GENERATED, 502L, "https://f/b.png", null, CANDIDATE);

        assertTrue(candidateService.discard(task.getId(), candA.getId()));
        assertEquals(DISCARDED, candidateMapper.selectById(candA.getId()).getSelectStatus());
        // 已弃用幂等
        assertTrue(candidateService.discard(task.getId(), candA.getId()));
        // 已弃用不可选用
        assertServiceException(() -> candidateService.select(task.getId(), candA.getId()),
                AI_CANDIDATE_STATUS_INVALID);

        candidateService.select(task.getId(), candB.getId());
        // 已选用不可直接弃用：需先选用其他候选替换
        assertServiceException(() -> candidateService.discard(task.getId(), candB.getId()),
                AI_CANDIDATE_STATUS_INVALID);
        assertEquals(SELECTED, candidateMapper.selectById(candB.getId()).getSelectStatus());
        // 无候选不存在
        assertServiceException(() -> candidateService.discard(task.getId(), 99999L), AI_CANDIDATE_NOT_FOUND);
    }

    // ========== refine ==========

    @Test
    public void testAddRefined_createsRefinedCandidateAndReplacesNodeOutputWithFullLineage() {
        AiGenerationTaskDO task = insertImageTask(SUCCEEDED);
        AiGenerationCandidateDO genA = insertCandidate(task, GENERATED, 501L, "https://f/a.png", null, CANDIDATE);
        AiGenerationCandidateDO genB = insertCandidate(task, GENERATED, 502L, "https://f/b.png", null, CANDIDATE);
        MaterialDO refinedMaterial = insertMaterial("retouched", "https://f/refined.png",
                MaterialTypeEnum.IMAGE.getType(), "1024x1024");

        // 无已选用候选时，精修来源取最新生成候选
        AiGenerationCandidateRespDTO resp = candidateService.addRefined(task.getId(), refinedMaterial.getId());

        assertEquals(REFINED, resp.getSourceType());
        assertEquals(SELECTED, resp.getSelectStatus());
        assertEquals(genB.getId(), resp.getParentCandidateId());
        assertEquals(refinedMaterial.getId(), resp.getRefinedMaterialId());
        assertEquals("https://f/refined.png", resp.getRefinedUrl());
        assertEquals(502L, resp.getGeneratedMaterialId());
        assertEquals("https://f/b.png", resp.getGeneratedUrl());
        assertEquals(List.of(11L, 12L), resp.getOriginalMaterialIds());
        assertEquals(3L, candidateMapper.selectCount());
        assertEquals(1L, candidateMapper.selectListByTaskId(task.getId()).stream()
                .filter(c -> SELECTED.equals(c.getSelectStatus())).count());
        assertEquals(genA.getId().longValue(), genA.getId());

        LaunchNodeOutputDO output = nodeOutputMapper.selectByUnique(100L, "IMAGE_GENERATION", 7L, "model");
        List<Map<String, Object>> assets = assetsOf(output);
        assertEquals(1, assets.size());
        Map<String, Object> asset = assets.get(0);
        assertEquals(refinedMaterial.getId(), num(asset.get("materialId")));
        assertEquals("https://f/refined.png", asset.get("url"));
        assertEquals(resp.getId(), num(asset.get("candidateId")));
        assertEquals(REFINED.longValue(), num(asset.get("sourceType")));
        assertEquals(502L, num(asset.get("generatedMaterialId")));
        assertEquals("https://f/b.png", asset.get("generatedUrl"));
        assertEquals(refinedMaterial.getId(), num(asset.get("refinedMaterialId")));
        assertEquals("https://f/refined.png", asset.get("refinedUrl"));
        assertEquals(List.of(11, 12), ((List<?>) asset.get("originalMaterialIds")).stream()
                .map(v -> ((Number) v).intValue()).toList());

        // 同素材重复上传精修：幂等不增行、节点输出仍单资产
        AiGenerationCandidateRespDTO again = candidateService.addRefined(task.getId(), refinedMaterial.getId());
        assertEquals(resp.getId(), again.getId());
        assertEquals(3L, candidateMapper.selectCount());
        assertEquals(1L, nodeOutputMapper.selectCount());
        assertEquals(1, assetsOf(nodeOutputMapper.selectByUnique(
                100L, "IMAGE_GENERATION", 7L, "model")).size());
    }

    @Test
    public void testAddRefined_parentFollowsSelectedGeneratedAndRefinedChain() {
        AiGenerationTaskDO task = insertImageTask(SUCCEEDED);
        AiGenerationCandidateDO genA = insertCandidate(task, GENERATED, 501L, "https://f/a.png", null, CANDIDATE);
        insertCandidate(task, GENERATED, 502L, "https://f/b.png", null, CANDIDATE);
        candidateService.select(task.getId(), genA.getId());
        MaterialDO material1 = insertMaterial("r1", "https://f/r1.png", MaterialTypeEnum.IMAGE.getType(), "800x800");
        AiGenerationCandidateDO refined1 = candidateMapper.selectById(
                candidateService.addRefined(task.getId(), material1.getId()).getId());
        assertEquals(genA.getId(), refined1.getParentCandidateId());

        MaterialDO material2 = insertMaterial("r2", "https://f/r2.png", MaterialTypeEnum.IMAGE.getType(), "800x800");
        AiGenerationCandidateDO refined2 = candidateMapper.selectById(
                candidateService.addRefined(task.getId(), material2.getId()).getId());
        // 连续精修仍回溯到同一生成候选，而非精修候选
        assertEquals(genA.getId(), refined2.getParentCandidateId());
        assertEquals(CANDIDATE, candidateMapper.selectById(refined1.getId()).getSelectStatus());
        AiGenerationCandidateRespDTO resp2 = candidateService.getCandidateList(task.getId()).stream()
                .filter(c -> c.getId().equals(refined2.getId())).findFirst().orElseThrow();
        assertEquals(501L, resp2.getGeneratedMaterialId());
        assertEquals(material2.getId(), resp2.getRefinedMaterialId());
    }

    @Test
    public void testAddRefined_rejectsMaterialMissingOrTypeMismatch() {
        AiGenerationTaskDO task = insertVideoTask(SUCCEEDED);
        insertCandidate(task, GENERATED, 701L, "https://f/v.mp4", null, CANDIDATE);
        MaterialDO imageMaterial = insertMaterial("img", "https://f/i.png",
                MaterialTypeEnum.IMAGE.getType(), "1024x1024");

        assertServiceException(() -> candidateService.addRefined(task.getId(), imageMaterial.getId()),
                AI_CANDIDATE_MATERIAL_MISMATCH);
        assertServiceException(() -> candidateService.addRefined(task.getId(), 88888L), MATERIAL_NOT_EXISTS);
        assertEquals(1L, candidateMapper.selectCount());
        assertEquals(0L, nodeOutputMapper.selectCount());
        // 视频任务上传视频素材可正常精修
        MaterialDO videoMaterial = insertMaterial("v2", "https://f/v2.mp4",
                MaterialTypeEnum.VIDEO.getType(), "");
        AiGenerationCandidateRespDTO resp = candidateService.addRefined(task.getId(), videoMaterial.getId());
        assertEquals(REFINED, resp.getSourceType());
        assertEquals(2L, candidateMapper.selectCount());
    }

    // ========== 跨任务 / 状态 / 旧任务 ==========

    @Test
    public void testSelectAndDiscard_crossTaskRejectedWithoutDirtyData() {
        AiGenerationTaskDO task1 = insertImageTask(SUCCEEDED);
        AiGenerationTaskDO task2 = insertImageTask(SUCCEEDED);
        AiGenerationCandidateDO cand1 = insertCandidate(task1, GENERATED, 501L, "https://f/a1.png", null, CANDIDATE);
        AiGenerationCandidateDO cand2 = insertCandidate(task2, GENERATED, 502L, "https://f/a2.png", null, CANDIDATE);

        assertServiceException(() -> candidateService.select(task1.getId(), cand2.getId()),
                AI_CANDIDATE_SCOPE_MISMATCH);
        assertServiceException(() -> candidateService.discard(task1.getId(), cand2.getId()),
                AI_CANDIDATE_SCOPE_MISMATCH);

        assertEquals(CANDIDATE, candidateMapper.selectById(cand1.getId()).getSelectStatus());
        assertEquals(CANDIDATE, candidateMapper.selectById(cand2.getId()).getSelectStatus());
        assertEquals(0L, nodeOutputMapper.selectCount());
    }

    @Test
    public void testTaskNotSucceeded_rejectedWithoutDirtyData() {
        AiGenerationTaskDO task = insertImageTask(RUNNING);
        AiGenerationCandidateDO cand = insertCandidate(task, GENERATED, 501L, "https://f/a.png", null, CANDIDATE);
        MaterialDO material = insertMaterial("m", "https://f/m.png", MaterialTypeEnum.IMAGE.getType(), "64x64");

        assertServiceException(() -> candidateService.select(task.getId(), cand.getId()),
                AI_CANDIDATE_TASK_NOT_READY);
        assertServiceException(() -> candidateService.discard(task.getId(), cand.getId()),
                AI_CANDIDATE_TASK_NOT_READY);
        assertServiceException(() -> candidateService.addRefined(task.getId(), material.getId()),
                AI_CANDIDATE_TASK_NOT_READY);
        assertServiceException(() -> candidateService.writeBack(task.getId()),
                AI_CANDIDATE_TASK_NOT_READY);

        assertEquals(CANDIDATE, candidateMapper.selectById(cand.getId()).getSelectStatus());
        assertEquals(1L, candidateMapper.selectCount());
        assertEquals(0L, nodeOutputMapper.selectCount());
    }

    @Test
    public void testLegacySucceededTaskWithoutCandidates_rejectedWithoutDirtyData() {
        AiGenerationTaskDO task = insertImageTask(SUCCEEDED);
        MaterialDO material = insertMaterial("m", "https://f/m.png", MaterialTypeEnum.IMAGE.getType(), "64x64");

        assertServiceException(() -> candidateService.select(task.getId(), 1L), AI_CANDIDATE_LEGACY_TASK);
        assertServiceException(() -> candidateService.discard(task.getId(), 1L), AI_CANDIDATE_LEGACY_TASK);
        assertServiceException(() -> candidateService.addRefined(task.getId(), material.getId()),
                AI_CANDIDATE_LEGACY_TASK);
        assertServiceException(() -> candidateService.writeBack(task.getId()), AI_CANDIDATE_LEGACY_TASK);

        assertEquals(0L, candidateMapper.selectCount());
        assertEquals(0L, nodeOutputMapper.selectCount());
        assertTrue(candidateService.getCandidateList(task.getId()).isEmpty());
    }

    @Test
    public void testSelectOrDiscard_unknownCandidate() {
        AiGenerationTaskDO task = insertImageTask(SUCCEEDED);
        insertCandidate(task, GENERATED, 501L, "https://f/a.png", null, CANDIDATE);

        assertServiceException(() -> candidateService.select(task.getId(), 99999L), AI_CANDIDATE_NOT_FOUND);
        assertServiceException(() -> candidateService.discard(task.getId(), 99999L), AI_CANDIDATE_NOT_FOUND);
    }

}
