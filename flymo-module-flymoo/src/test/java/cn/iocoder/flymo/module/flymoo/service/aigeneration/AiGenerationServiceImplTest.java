package cn.iocoder.flymo.module.flymoo.service.aigeneration;

import cn.iocoder.flymo.framework.common.enums.CommonStatusEnum;
import cn.iocoder.flymo.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.flymo.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.flymo.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.flymo.module.ai.enums.model.AiModelTypeEnum;
import cn.iocoder.flymo.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.flymo.module.ai.service.model.AiModelService;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationCallRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenParamsDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationCapabilityRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationCreateReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationRetryReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptSaveReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptVariableDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationCallDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationTaskDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.prompt.PromptCategoryDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.prompt.PromptDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchNodeOutputDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchTaskRecordDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationTaskMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.prompt.PromptCategoryMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.prompt.PromptMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchNodeOutputMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchTaskRecordMapper;
import cn.iocoder.flymo.module.flymoo.enums.AiGenTypeEnum;
import cn.iocoder.flymo.module.flymoo.enums.AiGenerationStatusEnum;
import cn.iocoder.flymo.module.flymoo.framework.config.FlymooProperties;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.adapter.GenerationContext;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.adapter.VideoGenerationAdapter;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.adapter.VideoGenerationAdapterRouter;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.adapter.VideoGenerationContextBuilder;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.capability.ModelCapabilityMatrix;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.capability.ModelCapabilityValidator;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.material.MaterialDO;
import cn.iocoder.flymo.module.flymoo.service.material.MaterialService;
import cn.iocoder.flymo.module.flymoo.service.prompt.PromptServiceImpl;
import cn.iocoder.flymo.module.flymoo.service.prompt.PromptService;
import cn.iocoder.flymo.module.flymoo.service.task.LaunchRequirementServiceImpl;
import cn.iocoder.flymo.framework.common.util.json.JsonUtils;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;

import static cn.iocoder.flymo.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * {@link AiGenerationServiceImpl} 的单元测试（H2 真实 DB + mock 基座模型服务/执行器）
 *
 * <p>覆盖：requestId 幂等、模型校验、提示词快照、afterCommit 投递、retry/cancel 守卫、恢复扫描。</p>
 */
@Import({AiGenerationServiceImpl.class, AiImageSizeCalculator.class, PromptServiceImpl.class,
        LaunchRequirementServiceImpl.class,
        FlymooProperties.class, ModelCapabilityMatrix.class, ModelCapabilityValidator.class})
@ImportAutoConfiguration(TransactionAutoConfiguration.class)
public class AiGenerationServiceImplTest extends BaseDbUnitTest {

    private static final Long MODEL_ID = 66L;
    private static final Integer PENDING = AiGenerationStatusEnum.PENDING.getStatus();
    private static final Integer RUNNING = AiGenerationStatusEnum.RUNNING.getStatus();
    private static final Integer SUCCEEDED = AiGenerationStatusEnum.SUCCEEDED.getStatus();
    private static final Integer FAILED = AiGenerationStatusEnum.FAILED.getStatus();
    private static final Integer CANCELED = AiGenerationStatusEnum.CANCELED.getStatus();
    private static final Integer OUTCOME_UNKNOWN = AiGenerationStatusEnum.OUTCOME_UNKNOWN.getStatus();

    @Resource
    private AiGenerationServiceImpl aiGenerationService;

    @Resource
    private AiGenerationTaskMapper taskMapper;

    @Resource
    private PromptMapper promptMapper;

    @Resource
    private PromptService promptService;

    @Resource
    private PromptCategoryMapper promptCategoryMapper;

    @Resource
    private LaunchTaskRecordMapper recordMapper;

    @Resource
    private LaunchNodeOutputMapper outputMapper;

    @MockitoBean
    private AiModelService aiModelService;

    @MockitoBean
    private AiImageGenerationExecutor imageExecutor;

    @MockitoBean
    private AiVideoGenerationExecutor videoExecutor;

    @MockitoBean
    private VideoGenerationAdapterRouter adapterRouter;

    @MockitoBean
    private VideoGenerationContextBuilder contextBuilder;

    @MockitoBean
    private AiGenerationResultService resultService;

    @MockitoBean
    private RedissonClient redissonClient;

    @MockitoBean
    private AiGenerationCallService callService;

    @MockitoBean
    private MaterialService materialService;

    @Resource
    private FlymooProperties properties;

    /**
     * 009：超分配置是共享 Spring bean，每个用例前复位默认值，避免跨用例污染
     * （尤其 model-id 若等于 MODEL_ID 会误拒后续用例）。
     */
    @BeforeEach
    public void resetUpscaleConfig() {
        FlymooProperties.Upscale upscale = properties.getAi().getUpscale();
        upscale.setEnabled(true);
        upscale.setModelId(null);
        upscale.setMaxFactor(4);
        properties.getAi().getImage().setMaxSide(1440);
        properties.getAi().getImage().setTierLongEdge(Map.of("1K", 1024, "2K", 1440, "4K", 3840));
    }

    private void configureUpscale(Long modelId, boolean enabled, int maxFactor) {
        FlymooProperties.Upscale upscale = properties.getAi().getUpscale();
        upscale.setModelId(modelId);
        upscale.setEnabled(enabled);
        upscale.setMaxFactor(maxFactor);
    }

    private void mockImageModel() {
        mockModel(MODEL_ID, AiModelTypeEnum.IMAGE.getType(), AiPlatformEnum.TONG_YI.getPlatform(),
                CommonStatusEnum.ENABLE.getStatus());
    }

    private void mockModel(Long id, Integer type, String platform, Integer status) {
        String modelCode = AiModelTypeEnum.IMAGE.getType().equals(type)
                ? "wanx2.1-t2i-plus"
                : (AiPlatformEnum.DOU_BAO.getPlatform().equals(platform)
                        ? "doubao-seedance-2-0-260128" : "wan2.7-t2v");
        mockModelWithCode(id, type, platform, status, modelCode);
    }

    private void mockModelWithCode(Long id, Integer type, String platform, Integer status, String modelCode) {
        when(aiModelService.getModel(id)).thenReturn(AiModelDO.builder()
                .id(id).keyId(1L).name("万相").model(modelCode)
                .platform(platform).type(type).sort(0).status(status).build());
    }

    private AiGenerationCreateReqDTO buildReq(String requestId) {
        AiGenParamsDTO params = new AiGenParamsDTO();
        params.setSizeTier("1K");
        params.setRatio("3:4");
        params.setCount(2);
        AiGenerationCreateReqDTO req = new AiGenerationCreateReqDTO();
        req.setRequestId(requestId);
        req.setProcessId(100L);
        req.setNodeCode("IMAGE_GENERATION");
        req.setStyleId(7L);
        req.setGenType(AiGenTypeEnum.IMAGE.getType());
        req.setModelId(MODEL_ID);
        req.setParams(params);
        req.setRefMaterialIds(List.of(11L, 12L));
        req.setPrompt("a white dress on a model");
        return req;
    }

    private AiGenerationTaskDO insertTask(String requestId, Integer status, LocalDateTime nextPollTime) {
        return insertTask(requestId, status, nextPollTime, "IMAGE_GENERATION");
    }

    private AiGenerationTaskDO insertTask(String requestId, Integer status, LocalDateTime nextPollTime, String nodeCode) {
        AiGenParamsDTO params = new AiGenParamsDTO();
        params.setSizeTier("1K");
        params.setRatio("1:1");
        params.setCount(1);
        AiGenerationTaskDO task = AiGenerationTaskDO.builder()
                .processId(100L).nodeCode(nodeCode).styleId(7L)
                .genType(AiGenTypeEnum.IMAGE.getType()).modelId(MODEL_ID)
                .params(params).promptId(0L).promptSnapshot("snapshot")
                .requestId(requestId).externalTaskId("").status(status)
                .errorMsg("").retryCount(0).nextPollTime(nextPollTime).build();
        taskMapper.insert(task);
        return task;
    }

    private void setUpdateTime(Long id, LocalDateTime updateTime) {
        taskMapper.update(null, new LambdaUpdateWrapper<AiGenerationTaskDO>()
                .eq(AiGenerationTaskDO::getId, id)
                .set(AiGenerationTaskDO::getUpdateTime, updateTime));
    }

    private void setCreateTime(Long id, LocalDateTime createTime) {
        taskMapper.update(null, new LambdaUpdateWrapper<AiGenerationTaskDO>()
                .eq(AiGenerationTaskDO::getId, id)
                .set(AiGenerationTaskDO::getCreateTime, createTime));
    }

    // ========== create ==========

    @Test
    public void testCreateTask_success_pendingAndDispatchAfterCommit() {
        mockImageModel();

        Long id = aiGenerationService.createTask(buildReq("req-1"));

        assertNotNull(id);
        AiGenerationTaskDO task = taskMapper.selectById(id);
        assertEquals(PENDING, task.getStatus());
        assertEquals(100L, task.getProcessId());
        assertEquals("IMAGE_GENERATION", task.getNodeCode());
        assertEquals(7L, task.getStyleId());
        assertEquals(AiGenTypeEnum.IMAGE.getType(), task.getGenType());
        assertEquals(MODEL_ID, task.getModelId());
        assertEquals("3:4", task.getParams().getRatio());
        assertEquals(2, task.getParams().getCount());
        assertEquals(List.of(11L, 12L), task.getRefMaterialIds());
        assertEquals("a white dress on a model", task.getPromptSnapshot());
        assertEquals(0L, task.getPromptId());
        assertEquals("", task.getPromptTemplateCode());
        assertEquals(0, task.getPromptVersion());
        assertTrue(task.getPromptVariables() == null || task.getPromptVariables().isEmpty());
        assertEquals("", task.getPromptNegativePrompt());
        assertEquals("", task.getExternalTaskId());
        assertEquals(0, task.getRetryCount());
        // 图片：next_poll_time=now，供恢复扫描
        assertNotNull(task.getNextPollTime());
        assertFalse(task.getNextPollTime().isAfter(LocalDateTime.now().plusSeconds(1)));
        // 事务提交后才投递，异步线程才能读到任务行
        verify(imageExecutor, times(1)).dispatch(id);
    }

    @Test
    public void testCreateTask_dispatchOnlyAfterRowIsCommitted() throws Exception {
        mockImageModel();
        AtomicReference<AiGenerationTaskDO> seenByOtherConnection = new AtomicReference<>();
        doAnswer(invocation -> {
            Long taskId = invocation.getArgument(0, Long.class);
            // 另起线程 = 另一条 DB 连接：事务未提交则读不到，证明投递发生在 afterCommit
            seenByOtherConnection.set(CompletableFuture.supplyAsync(() -> taskMapper.selectById(taskId)).get());
            return null;
        }).when(imageExecutor).dispatch(anyLong());

        Long id = aiGenerationService.createTask(buildReq("req-commit-order"));

        assertNotNull(seenByOtherConnection.get());
        assertEquals(id, seenByOtherConnection.get().getId());
        assertEquals(PENDING, seenByOtherConnection.get().getStatus());
    }

    @Test
    public void testCreateTask_duplicateRequestId_returnsSameId() {
        mockImageModel();
        Long first = aiGenerationService.createTask(buildReq("req-dup"));

        Long second = aiGenerationService.createTask(buildReq("req-dup"));

        assertEquals(first, second);
        assertEquals(1L, taskMapper.selectCount());
        verify(imageExecutor, times(1)).dispatch(first);
    }

    @Test
    public void testCreateTask_sameFingerprintDifferentRequestId_reusesExistingTask() {
        mockImageModel();
        Long first = aiGenerationService.createTask(buildReq("req-fp-1"));

        Long second = aiGenerationService.createTask(buildReq("req-fp-2"));

        assertEquals(first, second);
        assertEquals(1L, taskMapper.selectCount());
        AiGenerationTaskDO loaded = taskMapper.selectById(first);
        assertNotNull(loaded.getRequestFingerprint());
        verify(imageExecutor, times(1)).dispatch(first);
    }

    @Test
    public void testCreateTask_fingerprintLockBlockingAndHeldUntilCommit() {
        mockImageModel();
        RLock lock = mock(RLock.class);
        when(redissonClient.getLock(startsWith("flymoo:ai:fingerprint:"))).thenReturn(lock);
        when(lock.isHeldByCurrentThread()).thenReturn(true);
        AtomicReference<Boolean> unlocked = new AtomicReference<>(false);
        AtomicReference<Boolean> unlockedAtDispatch = new AtomicReference<>();
        doAnswer(invocation -> {
            unlocked.set(true);
            return null;
        }).when(lock).unlock();
        doAnswer(invocation -> {
            unlockedAtDispatch.set(unlocked.get());
            return null;
        }).when(imageExecutor).dispatch(anyLong());

        Long id = aiGenerationService.createTask(buildReq("req-lock-commit"));

        assertNotNull(id);
        verify(lock).lock();
        verify(lock, never()).tryLock();
        assertEquals(Boolean.FALSE, unlockedAtDispatch.get());
        assertEquals(Boolean.TRUE, unlocked.get());
    }

    @Test
    public void testCreateTask_differentFingerprint_createsNewTask() {
        mockImageModel();
        Long first = aiGenerationService.createTask(buildReq("req-fp-a"));
        AiGenerationCreateReqDTO other = buildReq("req-fp-b");
        other.setPrompt("another prompt");

        Long second = aiGenerationService.createTask(other);

        assertNotEquals(first, second);
        assertEquals(2L, taskMapper.selectCount());
        verify(imageExecutor, times(2)).dispatch(anyLong());
    }

    @Test
    public void testCreateTask_modelNotExists() {
        when(aiModelService.getModel(MODEL_ID)).thenReturn(null);

        assertServiceException(() -> aiGenerationService.createTask(buildReq("req-no-model")), AI_MODEL_NOT_EXISTS);

        assertEquals(0L, taskMapper.selectCount());
        verify(imageExecutor, never()).dispatch(anyLong());
    }

    @Test
    public void testCreateTask_modelDisabled() {
        mockModel(MODEL_ID, AiModelTypeEnum.IMAGE.getType(), AiPlatformEnum.TONG_YI.getPlatform(),
                CommonStatusEnum.DISABLE.getStatus());

        assertServiceException(() -> aiGenerationService.createTask(buildReq("req-disabled")), AI_MODEL_NOT_EXISTS);

        assertEquals(0L, taskMapper.selectCount());
    }

    @Test
    public void testCreateTask_modelTypeMismatch() {
        // genType=1(图片) 必须对应 ai_model.type=2；CHAT=1 不匹配
        mockModel(MODEL_ID, AiModelTypeEnum.CHAT.getType(), AiPlatformEnum.TONG_YI.getPlatform(),
                CommonStatusEnum.ENABLE.getStatus());

        assertServiceException(() -> aiGenerationService.createTask(buildReq("req-type")), AI_PARAM_UNSUPPORTED);

        assertEquals(0L, taskMapper.selectCount());
    }

    @Test
    public void testCreateTask_imagePlatformNotTongYi() {
        mockModel(MODEL_ID, AiModelTypeEnum.IMAGE.getType(), AiPlatformEnum.OPENAI.getPlatform(),
                CommonStatusEnum.ENABLE.getStatus());

        assertServiceException(() -> aiGenerationService.createTask(buildReq("req-platform")), AI_PARAM_UNSUPPORTED);

        assertEquals(0L, taskMapper.selectCount());
    }

    @Test
    public void testCreateTask_video_success_pendingAndDispatchVideoExecutor() {
        mockModel(MODEL_ID, AiModelTypeEnum.VIDEO.getType(), AiPlatformEnum.DOU_BAO.getPlatform(),
                CommonStatusEnum.ENABLE.getStatus());

        Long id = aiGenerationService.createTask(buildVideoReq("req-video-ok"));

        AiGenerationTaskDO task = taskMapper.selectById(id);
        assertEquals(PENDING, task.getStatus());
        assertEquals(AiGenTypeEnum.VIDEO.getType(), task.getGenType());
        assertEquals(5, task.getParams().getDurationSeconds());
        assertEquals("16:9", task.getParams().getRatio());
        // 视频走视频执行器，不走图片执行器
        verify(videoExecutor, times(1)).dispatch(id);
        verify(imageExecutor, never()).dispatch(anyLong());
    }

    @Test
    public void testCreateTask_video_tongYiPlatform_success() {
        // 011：百炼通义万相视频适配器（platform=TongYi）与 Seedance 并存
        mockModel(MODEL_ID, AiModelTypeEnum.VIDEO.getType(), AiPlatformEnum.TONG_YI.getPlatform(),
                CommonStatusEnum.ENABLE.getStatus());

        Long id = aiGenerationService.createTask(buildVideoReq("req-video-tongyi"));

        AiGenerationTaskDO task = taskMapper.selectById(id);
        assertEquals(PENDING, task.getStatus());
        assertEquals(AiGenTypeEnum.VIDEO.getType(), task.getGenType());
        verify(videoExecutor, times(1)).dispatch(id);
        verify(imageExecutor, never()).dispatch(anyLong());
    }

    @Test
    public void testCreateTask_video_unsupportedPlatform_rejected() {
        // 不在已接入平台集合（DouBao/TongYi）的模型直接拒绝
        mockModel(MODEL_ID, AiModelTypeEnum.VIDEO.getType(), AiPlatformEnum.GEMINI.getPlatform(),
                CommonStatusEnum.ENABLE.getStatus());

        assertServiceException(() -> aiGenerationService.createTask(buildVideoReq("req-video-gemini")),
                AI_PARAM_UNSUPPORTED);

        assertEquals(0L, taskMapper.selectCount());
        verify(videoExecutor, never()).dispatch(anyLong());
    }

    @Test
    public void testCreateTask_video_modelTypeMismatch_rejected() {
        // genType=2(视频) 必须对应 ai_model.type=4；图片模型(type=2)不匹配
        mockModel(MODEL_ID, AiModelTypeEnum.IMAGE.getType(), AiPlatformEnum.DOU_BAO.getPlatform(),
                CommonStatusEnum.ENABLE.getStatus());

        assertServiceException(() -> aiGenerationService.createTask(buildVideoReq("req-video-type")),
                AI_PARAM_UNSUPPORTED);

        assertEquals(0L, taskMapper.selectCount());
    }

    @Test
    public void testCreateTask_video_invalidDuration_rejected() {
        mockModel(MODEL_ID, AiModelTypeEnum.VIDEO.getType(), AiPlatformEnum.DOU_BAO.getPlatform(),
                CommonStatusEnum.ENABLE.getStatus());
        AiGenerationCreateReqDTO req = buildVideoReq("req-video-duration");
        req.getParams().setDurationSeconds(3);

        assertServiceException(() -> aiGenerationService.createTask(req), AI_PARAM_UNSUPPORTED);

        assertEquals(0L, taskMapper.selectCount());
    }

    @Test
    public void testCreateTask_video_nullDuration_rejected() {
        mockModel(MODEL_ID, AiModelTypeEnum.VIDEO.getType(), AiPlatformEnum.DOU_BAO.getPlatform(),
                CommonStatusEnum.ENABLE.getStatus());
        AiGenerationCreateReqDTO req = buildVideoReq("req-video-null-duration");
        req.getParams().setDurationSeconds(null);

        assertServiceException(() -> aiGenerationService.createTask(req), AI_PARAM_UNSUPPORTED);

        assertEquals(0L, taskMapper.selectCount());
    }

    @Test
    public void testCreateTask_video_invalidRatio_rejected() {
        mockModel(MODEL_ID, AiModelTypeEnum.VIDEO.getType(), AiPlatformEnum.DOU_BAO.getPlatform(),
                CommonStatusEnum.ENABLE.getStatus());
        AiGenerationCreateReqDTO req = buildVideoReq("req-video-ratio");
        req.getParams().setRatio("2:1");

        assertServiceException(() -> aiGenerationService.createTask(req), AI_PARAM_UNSUPPORTED);

        assertEquals(0L, taskMapper.selectCount());
    }

    // ========== 030 能力矩阵前置校验 ==========

    @Test
    public void testCreateTask_undeclaredJsonField_rejectedWithExplicitError() {
        mockImageModel();
        AiGenParamsDTO params = JsonUtils.parseObject(
                "{\"sizeTier\":\"1K\",\"ratio\":\"3:4\",\"count\":2,\"foo\":\"bar\"}", AiGenParamsDTO.class);
        AiGenerationCreateReqDTO req = buildReq("req-undeclared");
        req.setParams(params);

        assertServiceException(() -> aiGenerationService.createTask(req), AI_PARAM_UNDECLARED, "foo");

        assertEquals(0L, taskMapper.selectCount());
        verify(imageExecutor, never()).dispatch(anyLong());
    }

    @Test
    public void testCreateTask_imageCarriesVideoField_rejected() {
        mockImageModel();
        AiGenerationCreateReqDTO req = buildReq("req-image-video-field");
        req.getParams().setDurationSeconds(5);

        assertServiceException(() -> aiGenerationService.createTask(req), AI_PARAM_UNDECLARED, "durationSeconds");

        assertEquals(0L, taskMapper.selectCount());
    }

    @Test
    public void testCreateTask_videoCarriesImageField_rejected() {
        mockModel(MODEL_ID, AiModelTypeEnum.VIDEO.getType(), AiPlatformEnum.DOU_BAO.getPlatform(),
                CommonStatusEnum.ENABLE.getStatus());
        AiGenerationCreateReqDTO req = buildVideoReq("req-video-image-field");
        req.getParams().setSizeTier("1K");

        assertServiceException(() -> aiGenerationService.createTask(req), AI_PARAM_UNDECLARED, "sizeTier");

        assertEquals(0L, taskMapper.selectCount());
    }

    @Test
    public void testCreateTask_imageParams_officialRanges() {
        mockImageModel();
        AiGenerationCreateReqDTO count5 = buildReq("req-count-5");
        count5.getParams().setCount(5);
        assertServiceException(() -> aiGenerationService.createTask(count5), AI_PARAM_UNSUPPORTED);

        AiGenerationCreateReqDTO longPrompt = buildReq("req-prompt-long");
        longPrompt.setPrompt("x".repeat(501));
        assertServiceException(() -> aiGenerationService.createTask(longPrompt), AI_PARAM_UNSUPPORTED);

        assertEquals(0L, taskMapper.selectCount());
    }

    @Test
    public void testCreateTask_unknownMatrixModel_rejected() {
        mockModelWithCode(MODEL_ID, AiModelTypeEnum.VIDEO.getType(), AiPlatformEnum.DOU_BAO.getPlatform(),
                CommonStatusEnum.ENABLE.getStatus(), "doubao-seedance-1-0-250428");

        assertServiceException(() -> aiGenerationService.createTask(buildVideoReq("req-video-unknown-model")),
                AI_PARAM_UNSUPPORTED);

        assertEquals(0L, taskMapper.selectCount());
    }

    @Test
    public void testCreateTask_video_seedanceFirstLastFrames_success() {
        mockModel(MODEL_ID, AiModelTypeEnum.VIDEO.getType(), AiPlatformEnum.DOU_BAO.getPlatform(),
                CommonStatusEnum.ENABLE.getStatus());
        AiGenerationCreateReqDTO req = buildVideoReq("req-video-first-last");
        req.setRefMaterialIds(List.of(11L, 12L));

        Long id = aiGenerationService.createTask(req);

        assertEquals(PENDING, taskMapper.selectById(id).getStatus());
        verify(videoExecutor, times(1)).dispatch(id);
    }

    @Test
    public void testCreateTask_video_moreThanTwoRefs_rejected() {
        mockModel(MODEL_ID, AiModelTypeEnum.VIDEO.getType(), AiPlatformEnum.DOU_BAO.getPlatform(),
                CommonStatusEnum.ENABLE.getStatus());
        AiGenerationCreateReqDTO req = buildVideoReq("req-video-three-refs");
        req.setRefMaterialIds(List.of(11L, 12L, 13L));

        assertServiceException(() -> aiGenerationService.createTask(req), AI_PARAM_UNSUPPORTED);

        assertEquals(0L, taskMapper.selectCount());
    }

    @Test
    public void testCreateTask_video_tongYiT2VWithRefs_rejected() {
        mockModel(MODEL_ID, AiModelTypeEnum.VIDEO.getType(), AiPlatformEnum.TONG_YI.getPlatform(),
                CommonStatusEnum.ENABLE.getStatus());
        AiGenerationCreateReqDTO req = buildVideoReq("req-video-tongyi-refs");
        req.setRefMaterialIds(List.of(11L));

        assertServiceException(() -> aiGenerationService.createTask(req), AI_PARAM_UNSUPPORTED);

        assertEquals(0L, taskMapper.selectCount());
    }

    @Test
    public void testCreateTask_video_bailianI2V_success() {
        mockModelWithCode(MODEL_ID, AiModelTypeEnum.VIDEO.getType(), AiPlatformEnum.TONG_YI.getPlatform(),
                CommonStatusEnum.ENABLE.getStatus(), "wan2.7-i2v-2026-04-25");
        AiGenerationCreateReqDTO req = buildVideoReq("req-video-bailian-i2v");
        req.setRefMaterialIds(List.of(11L));

        Long id = aiGenerationService.createTask(req);

        assertEquals(PENDING, taskMapper.selectById(id).getStatus());
        verify(videoExecutor, times(1)).dispatch(id);
    }

    @Test
    public void testCreateTask_video_bailianAudioEnabledTrue_rejected() {
        mockModel(MODEL_ID, AiModelTypeEnum.VIDEO.getType(), AiPlatformEnum.TONG_YI.getPlatform(),
                CommonStatusEnum.ENABLE.getStatus());
        AiGenerationCreateReqDTO req = buildVideoReq("req-video-bailian-audio");
        req.getParams().setAudioEnabled(true);

        assertServiceException(() -> aiGenerationService.createTask(req), AI_PARAM_UNSUPPORTED);

        assertEquals(0L, taskMapper.selectCount());
    }

    @Test
    public void testCreateTask_video_seedance25FirstFrameRequiresAdaptiveRatio() {
        mockModelWithCode(MODEL_ID, AiModelTypeEnum.VIDEO.getType(), AiPlatformEnum.DOU_BAO.getPlatform(),
                CommonStatusEnum.ENABLE.getStatus(), "doubao-seedance-2-5-260628");
        AiGenerationCreateReqDTO invalid = buildVideoReq("req-video-25-ratio");
        invalid.setRefMaterialIds(List.of(11L));
        assertServiceException(() -> aiGenerationService.createTask(invalid), AI_PARAM_UNSUPPORTED);

        AiGenerationCreateReqDTO valid = buildVideoReq("req-video-25-adaptive");
        valid.setRefMaterialIds(List.of(11L));
        valid.getParams().setRatio("adaptive");
        Long id = aiGenerationService.createTask(valid);

        assertEquals(PENDING, taskMapper.selectById(id).getStatus());
        assertEquals("adaptive", taskMapper.selectById(id).getParams().getRatio());
    }

    @Test
    public void testCreateTask_unknownGenType() {
        mockImageModel();
        AiGenerationCreateReqDTO req = buildReq("req-gen-type");
        req.setGenType(9);

        assertServiceException(() -> aiGenerationService.createTask(req), AI_PARAM_UNSUPPORTED);
    }

    @Test
    public void testCreateTask_promptSnapshotFromPromptId() {
        mockImageModel();
        promptMapper.insert(PromptDO.builder().categoryId(1L).name("白裙")
                .systemPrompt("you are a fashion photographer")
                .userPrompt("white dress, studio light").description("").status(0).build());
        Long promptId = promptMapper.selectOne(PromptDO::getName, "白裙").getId();
        AiGenerationCreateReqDTO req = buildReq("req-prompt");
        req.setPromptId(promptId);
        req.setPrompt("ignored hand filled");

        Long id = aiGenerationService.createTask(req);

        AiGenerationTaskDO task = taskMapper.selectById(id);
        assertEquals(promptId, task.getPromptId());
        assertEquals("you are a fashion photographer\nwhite dress, studio light", task.getPromptSnapshot());
        // 旧 promptId 用法兼容：无模板编码/变量，版本取行默认 1
        assertEquals("", task.getPromptTemplateCode());
        assertTrue(task.getPromptVariables() == null || task.getPromptVariables().isEmpty());
        assertEquals("", task.getPromptNegativePrompt());
    }

    @Test
    public void testCreateTask_templateVariablesRendered_snapshotRecordsMetadata() {
        mockImageModel();
        promptMapper.insert(PromptDO.builder().categoryId(1L).templateCode("WHITE_BG").version(2)
                .name("白底模板").systemPrompt("photographer {{styleNo}}")
                .userPrompt("color {{color}}, keep {{undeclared}}")
                .negativePrompt("blurry, low quality")
                .variables(List.of(
                        PromptVariableDTO.builder().name("styleNo").label("款号").required(true).build(),
                        PromptVariableDTO.builder().name("color").label("颜色").required(false)
                                .defaultValue("white").build()))
                .description("").status(0).build());
        Long promptId = promptMapper.selectOne(PromptDO::getName, "白底模板").getId();
        AiGenerationCreateReqDTO req = buildReq("req-template-vars");
        req.setPromptId(promptId);
        req.setPromptVariables(Map.of("styleNo", "A-100", "extra", "ignored"));

        Long id = aiGenerationService.createTask(req);

        AiGenerationTaskDO task = taskMapper.selectById(id);
        assertEquals(promptId, task.getPromptId());
        assertEquals("WHITE_BG", task.getPromptTemplateCode());
        assertEquals(2, task.getPromptVersion());
        assertEquals(Map.of("styleNo", "A-100", "color", "white"), task.getPromptVariables());
        assertEquals("blurry, low quality", task.getPromptNegativePrompt());
        assertEquals("photographer A-100\ncolor white, keep {{undeclared}}", task.getPromptSnapshot());
    }

    @Test
    public void testCreateTask_templateVariablesFromRequirementSheet() {
        mockImageModel();
        recordMapper.insert(LaunchTaskRecordDO.builder()
                .processId(100L).nodeCode("STYLING_PLAN_OUTPUT").taskId("task-record-1")
                .formData(Map.of(
                        "personaRole", "25岁女性",
                        "sceneDesc", "纯白影棚",
                        "actionDesc", "侧身回眸",
                        "colorList", "红色、蓝色"))
                .build());        outputMapper.insert(LaunchNodeOutputDO.builder()
                .processId(100L).nodeCode("STYLING_PLAN_OUTPUT").styleId(0L)
                .outputCode("compositionDesc").dataType("Text")
                .content("居中构图").taskId("task-record-1").build());
        promptMapper.insert(PromptDO.builder().categoryId(1L).templateCode("REQ_SHEET").version(1)
                .name("需求单变量模板").systemPrompt("sys")
                .userPrompt("{{persona_role}}|{{scene}}|{{action}}|{{color_list}}|{{composition}}")
                .variables(List.of(
                        PromptVariableDTO.builder().name("persona_role").required(true).build(),
                        PromptVariableDTO.builder().name("scene").required(true).build(),
                        PromptVariableDTO.builder().name("action").required(true).build(),
                        PromptVariableDTO.builder().name("color_list").required(true).build(),
                        PromptVariableDTO.builder().name("composition").required(true).build()))
                .description("").status(0).build());
        Long promptId = promptMapper.selectOne(PromptDO::getName, "需求单变量模板").getId();
        AiGenerationCreateReqDTO req = buildReq("req-template-req-sheet");
        req.setPromptId(promptId);
        // 请求显式值优先，其余取视觉需求单
        req.setPromptVariables(Map.of("action", "正面站立"));

        Long id = aiGenerationService.createTask(req);

        AiGenerationTaskDO task = taskMapper.selectById(id);
        assertEquals("sys\n25岁女性|纯白影棚|正面站立|红色、蓝色|居中构图", task.getPromptSnapshot());
        assertEquals(Map.of(
                "persona_role", "25岁女性",
                "scene", "纯白影棚",
                "action", "正面站立",
                "color_list", "红色、蓝色",
                "composition", "居中构图"), task.getPromptVariables());
    }

    @Test
    public void testCreateTask_templateMissingRequiredVariableRejected() {        mockImageModel();
        promptMapper.insert(PromptDO.builder().categoryId(1L).templateCode("WHITE_BG").version(1)
                .name("必填变量模板").systemPrompt("sys").userPrompt("style {{styleNo}} / {{color}}")
                .variables(List.of(
                        PromptVariableDTO.builder().name("styleNo").required(true).build(),
                        PromptVariableDTO.builder().name("color").required(true).build()))
                .description("").status(0).build());
        Long promptId = promptMapper.selectOne(PromptDO::getName, "必填变量模板").getId();
        AiGenerationCreateReqDTO req = buildReq("req-template-missing");
        req.setPromptId(promptId);
        req.setPromptVariables(Map.of("styleNo", "A-1"));

        assertServiceException(() -> aiGenerationService.createTask(req), AI_PROMPT_VARIABLE_MISSING, "color");

        assertEquals(0L, taskMapper.selectCount());
        verify(imageExecutor, never()).dispatch(anyLong());
    }

    @Test
    public void testCreateTask_templateEdited_newVersionOnlyAffectsNewTasks_oldTaskSnapshotRestorable() {
        mockImageModel();
        PromptCategoryDO category = PromptCategoryDO.builder().name("图片生成").description("").build();
        promptCategoryMapper.insert(category);
        Long categoryId = category.getId();
        Long v1Id = promptService.savePrompt(templateSaveReq(categoryId, "WHITE_BG", "v1 {{styleNo}}", "old negative"));
        AiGenerationCreateReqDTO firstReq = buildReq("req-template-v1");
        firstReq.setPromptId(v1Id);
        firstReq.setPromptVariables(Map.of("styleNo", "A-1"));
        Long firstTaskId = aiGenerationService.createTask(firstReq);

        // 编辑同一模板：生成 v2，不覆盖 v1
        PromptSaveReqDTO editReq = templateSaveReq(categoryId, "WHITE_BG", "v2 {{styleNo}}", "new negative");
        editReq.setId(v1Id);
        Long v2Id = promptService.savePrompt(editReq);
        assertNotEquals(v1Id, v2Id);

        // 旧任务仍按 v1 快照还原
        AiGenerationTaskDO oldTask = taskMapper.selectById(firstTaskId);
        assertEquals(1, oldTask.getPromptVersion());
        assertEquals("v1 A-1", oldTask.getPromptSnapshot());
        assertEquals("old negative", oldTask.getPromptNegativePrompt());
        AiGenerationRespDTO oldResp = aiGenerationService.getTask(firstTaskId);
        assertEquals("WHITE_BG", oldResp.getPromptTemplateCode());
        assertEquals(1, oldResp.getPromptVersion());
        assertEquals("A-1", oldResp.getPromptVariables().get("styleNo"));
        assertEquals("old negative", oldResp.getPromptNegativePrompt());
        assertEquals("v1 A-1", oldResp.getPromptSnapshot());
        // 旧版本行仍可查且内容未变
        assertEquals("v1 {{styleNo}}", promptService.getPrompt(v1Id).getUserPrompt());

        // 新任务使用 v2
        AiGenerationCreateReqDTO secondReq = buildReq("req-template-v2");
        secondReq.setPromptId(v2Id);
        secondReq.setPromptVariables(Map.of("styleNo", "A-2"));
        Long secondTaskId = aiGenerationService.createTask(secondReq);
        AiGenerationTaskDO newTask = taskMapper.selectById(secondTaskId);
        assertEquals(2, newTask.getPromptVersion());
        assertEquals("v2 A-2", newTask.getPromptSnapshot());
        assertEquals("new negative", newTask.getPromptNegativePrompt());
    }

    private PromptSaveReqDTO templateSaveReq(Long categoryId, String templateCode, String userPrompt,
                                             String negativePrompt) {
        PromptSaveReqDTO req = new PromptSaveReqDTO();
        req.setCategoryId(categoryId);
        req.setTemplateCode(templateCode);
        req.setName("白底模板");
        req.setSystemPrompt("");
        req.setUserPrompt(userPrompt);
        req.setNegativePrompt(negativePrompt);
        req.setVariables(List.of(PromptVariableDTO.builder().name("styleNo").label("款号")
                .required(true).build()));
        req.setDescription("");
        return req;
    }

    @Test
    public void testCreateTask_promptSnapshotUserOnlyWhenNoSystem() {
        mockImageModel();
        promptMapper.insert(PromptDO.builder().categoryId(1L).name("无系统")
                .systemPrompt("").userPrompt("only user").description("").status(0).build());
        Long promptId = promptMapper.selectOne(PromptDO::getName, "无系统").getId();
        AiGenerationCreateReqDTO req = buildReq("req-prompt2");
        req.setPromptId(promptId);

        Long id = aiGenerationService.createTask(req);

        assertEquals("only user", taskMapper.selectById(id).getPromptSnapshot());
    }

    @Test
    public void testCreateTask_promptNotExists() {
        mockImageModel();
        AiGenerationCreateReqDTO req = buildReq("req-prompt-missing");
        req.setPromptId(999L);

        assertServiceException(() -> aiGenerationService.createTask(req), PROMPT_NOT_EXISTS);

        assertEquals(0L, taskMapper.selectCount());
    }

    @Test
    public void testCreateTask_blankPromptRejected() {
        mockImageModel();
        AiGenerationCreateReqDTO req = buildReq("req-blank");
        req.setPrompt("   ");

        assertServiceException(() -> aiGenerationService.createTask(req), AI_PARAM_UNSUPPORTED);

        assertEquals(0L, taskMapper.selectCount());
    }

    @Test
    public void testCreateTask_4kRejectedWhenUpscaleUnconfigured() {
        // 008 契约变更：原 testCreateTask_4kRejectedUntil009 断言「4K 一律拒绝」。
        // 009 改为「4K 需超分，超分不可用（默认 model-id 未配）才拒绝」，配置后可成功（见下）。
        mockImageModel();
        AiGenerationCreateReqDTO req = buildReq("req-4k");
        req.getParams().setSizeTier("4K");

        assertServiceException(() -> aiGenerationService.createTask(req), AI_PARAM_UNSUPPORTED);

        assertEquals(0L, taskMapper.selectCount());
    }

    @Test
    public void testCreateTask_4kSuccessWhenUpscaleConfigured() {
        mockImageModel();
        configureUpscale(99L, true, 4);
        AiGenerationCreateReqDTO req = buildReq("req-4k-ok");
        req.getParams().setSizeTier("4K");

        Long id = aiGenerationService.createTask(req);

        assertEquals(PENDING, taskMapper.selectById(id).getStatus());
        assertEquals("4K", taskMapper.selectById(id).getParams().getSizeTier());
        verify(imageExecutor, times(1)).dispatch(id);
    }

    @Test
    public void testCreateTask_4kRejectedWhenUpscaleDisabled() {
        mockImageModel();
        configureUpscale(99L, false, 4);
        AiGenerationCreateReqDTO req = buildReq("req-4k-disabled");
        req.getParams().setSizeTier("4K");

        assertServiceException(() -> aiGenerationService.createTask(req), AI_PARAM_UNSUPPORTED);

        assertEquals(0L, taskMapper.selectCount());
        verify(imageExecutor, never()).dispatch(anyLong());
    }

    @Test
    public void testCreateTask_4kRejectedWhenRequiredExceedsMaxFactor() {
        // 口径调和：maxFactor=2 时 4K 所需倍数=3（未钳制）> 2 → 拒绝；
        // 执行 Plan 倍数虽钳制为 2，但校验用未钳制 required，超界档位不得放行。
        mockImageModel();
        configureUpscale(99L, true, 2);
        AiGenerationCreateReqDTO req = buildReq("req-4k-overfactor");
        req.getParams().setSizeTier("4K");

        assertServiceException(() -> aiGenerationService.createTask(req), AI_PARAM_UNSUPPORTED);

        assertEquals(0L, taskMapper.selectCount());
    }

    @Test
    public void testCreateTask_upscaleModelIdRejectedAsGenerationModel() {
        // 超分模型记录（wanx2.1-imageedit）只服务超分，不得作为生成模型建档
        mockImageModel();
        configureUpscale(MODEL_ID, true, 4);
        AiGenerationCreateReqDTO req = buildReq("req-upscale-model");

        assertServiceException(() -> aiGenerationService.createTask(req), AI_PARAM_UNSUPPORTED);

        assertEquals(0L, taskMapper.selectCount());
    }

    @Test
    public void testCreateTask_2kOkEvenWhenUpscaleUnconfigured() {
        // 2K 无需超分（required=1），即使超分未配置也可创建
        mockImageModel();
        AiGenerationCreateReqDTO req = buildReq("req-2k");
        req.getParams().setSizeTier("2K");

        Long id = aiGenerationService.createTask(req);

        assertEquals(PENDING, taskMapper.selectById(id).getStatus());
    }

    @Test
    public void testCreateTask_countOutOfRange() {
        mockImageModel();
        AiGenerationCreateReqDTO req = buildReq("req-count");
        req.getParams().setCount(11);

        assertServiceException(() -> aiGenerationService.createTask(req), AI_PARAM_UNSUPPORTED);

        req.getParams().setCount(0);
        assertServiceException(() -> aiGenerationService.createTask(req), AI_PARAM_UNSUPPORTED);

        assertEquals(0L, taskMapper.selectCount());
    }

    @Test
    public void testCreateTask_styleIdDefaultsToZero() {
        mockImageModel();
        AiGenerationCreateReqDTO req = buildReq("req-style");
        req.setStyleId(null);

        Long id = aiGenerationService.createTask(req);

        assertEquals(0L, taskMapper.selectById(id).getStyleId());
    }

    // ========== get / list / refresh ==========

    @Test
    public void testGetTask_success() {
        AiGenerationTaskDO task = insertTask("req-get", RUNNING, null);
        taskMapper.updateSucceeded(task.getId(), List.of(101L, 102L));

        AiGenerationRespDTO resp = aiGenerationService.getTask(task.getId());

        assertEquals(task.getId(), resp.getId());
        assertEquals(100L, resp.getProcessId());
        assertEquals("IMAGE_GENERATION", resp.getNodeCode());
        assertEquals(SUCCEEDED, resp.getStatus());
        assertEquals(List.of(101L, 102L), resp.getResultMaterialIds());
        assertNotNull(resp.getCreateTime());
    }

    @Test
    public void testGetTask_notExists() {
        assertServiceException(() -> aiGenerationService.getTask(999L), AI_TASK_NOT_EXISTS);
    }

    @Test
    public void testGetTaskList_batchHistoryNewestFirst() {
        AiGenerationTaskDO first = insertTask("req-list-1", PENDING, null);
        AiGenerationTaskDO second = insertTask("req-list-2", PENDING, null);
        insertTask("req-list-other-node", PENDING, null, "RETOUCH");

        List<AiGenerationRespDTO> list = aiGenerationService.getTaskList(100L, "IMAGE_GENERATION");

        assertEquals(2, list.size());
        assertEquals(second.getId(), list.get(0).getId());
        assertEquals(first.getId(), list.get(1).getId());
    }

    @Test
    public void testRefreshTask_imageReturnsLocalStatus_noExternalCall() {
        AiGenerationTaskDO task = insertTask("req-refresh", RUNNING, null);

        AiGenerationRespDTO resp = aiGenerationService.refreshTask(task.getId());

        assertEquals(RUNNING, resp.getStatus());
        assertEquals(RUNNING, taskMapper.selectById(task.getId()).getStatus());
        verifyNoInteractions(aiModelService);
    }

    @Test
    public void testRefreshTask_notExists() {
        assertServiceException(() -> aiGenerationService.refreshTask(999L), AI_TASK_NOT_EXISTS);
    }

    // ========== retry ==========

    @Test
    public void testRetryTask_failedToPending_andRedispatch() {
        AiGenerationTaskDO task = insertTask("req-retry", FAILED, null);

        AiGenerationRetryReqDTO req = new AiGenerationRetryReqDTO();
        req.setId(task.getId());
        aiGenerationService.retryTask(req);

        AiGenerationTaskDO loaded = taskMapper.selectById(task.getId());
        assertEquals(PENDING, loaded.getStatus());
        assertEquals(1, loaded.getRetryCount());
        assertNotNull(loaded.getNextPollTime());
        verify(imageExecutor, times(1)).dispatch(task.getId());
    }

    @Test
    public void testRetryTask_swapModelValidated() {
        AiGenerationTaskDO task = insertTask("req-retry-swap", FAILED, null);
        mockModel(88L, AiModelTypeEnum.IMAGE.getType(), AiPlatformEnum.TONG_YI.getPlatform(),
                CommonStatusEnum.ENABLE.getStatus());
        AiGenerationRetryReqDTO req = new AiGenerationRetryReqDTO();
        req.setId(task.getId());
        req.setModelId(88L);

        aiGenerationService.retryTask(req);

        assertEquals(88L, taskMapper.selectById(task.getId()).getModelId());
    }

    @Test
    public void testRetryTask_swapModelInvalid_noStateChange() {
        AiGenerationTaskDO task = insertTask("req-retry-bad-swap", FAILED, null);
        when(aiModelService.getModel(88L)).thenReturn(null);
        AiGenerationRetryReqDTO req = new AiGenerationRetryReqDTO();
        req.setId(task.getId());
        req.setModelId(88L);

        assertServiceException(() -> aiGenerationService.retryTask(req), AI_MODEL_NOT_EXISTS);

        assertEquals(FAILED, taskMapper.selectById(task.getId()).getStatus());
        verify(imageExecutor, never()).dispatch(anyLong());
    }

    @Test
    public void testRetryTask_onlyFailedOrUnknownAllowed() {
        for (Integer status : List.of(PENDING, RUNNING, SUCCEEDED, CANCELED)) {
            AiGenerationTaskDO task = insertTask("req-retry-" + status, status, null);
            AiGenerationRetryReqDTO req = new AiGenerationRetryReqDTO();
            req.setId(task.getId());

            assertServiceException(() -> aiGenerationService.retryTask(req), AI_TASK_STATUS_INVALID);
            assertEquals(status, taskMapper.selectById(task.getId()).getStatus());
        }
        verify(imageExecutor, never()).dispatch(anyLong());
    }

    @Test
    public void testRetryTask_outcomeUnknownRequiresConfirmAndReason() {
        AiGenerationTaskDO task = insertTask("req-retry-unknown-no-confirm", OUTCOME_UNKNOWN, null);
        AiGenerationRetryReqDTO req = new AiGenerationRetryReqDTO();
        req.setId(task.getId());

        assertServiceException(() -> aiGenerationService.retryTask(req), AI_RETRY_CONFIRM_REQUIRED);
        assertEquals(OUTCOME_UNKNOWN, taskMapper.selectById(task.getId()).getStatus());

        req.setConfirmedUnknownBilling(true);
        assertServiceException(() -> aiGenerationService.retryTask(req), AI_RETRY_CONFIRM_REQUIRED);
        assertEquals(OUTCOME_UNKNOWN, taskMapper.selectById(task.getId()).getStatus());
        verify(imageExecutor, never()).dispatch(anyLong());
    }

    @Test
    public void testRetryTask_outcomeUnknownConfirmed_auditsAndRedispatch() {
        AiGenerationTaskDO task = insertTask("req-retry-unknown-ok", OUTCOME_UNKNOWN, null);
        AiGenerationRetryReqDTO req = new AiGenerationRetryReqDTO();
        req.setId(task.getId());
        req.setConfirmedUnknownBilling(true);
        req.setConfirmReason("已核对百炼账单，确认未计费");

        aiGenerationService.retryTask(req);

        AiGenerationTaskDO loaded = taskMapper.selectById(task.getId());
        assertEquals(PENDING, loaded.getStatus());
        assertEquals(1, loaded.getRetryCount());
        assertEquals(0L, loaded.getRetryConfirmedBy());
        assertNotNull(loaded.getRetryConfirmedAt());
        assertEquals("已核对百炼账单，确认未计费", loaded.getRetryConfirmReason());
        verify(imageExecutor, times(1)).dispatch(task.getId());
    }

    @Test
    public void testRetryTask_notExists() {
        AiGenerationRetryReqDTO req = new AiGenerationRetryReqDTO();
        req.setId(999L);

        assertServiceException(() -> aiGenerationService.retryTask(req), AI_TASK_NOT_EXISTS);
    }

    // ========== getTaskCalls ==========

    @Test
    public void testGetTaskCalls_readSideSanitizesLegacySecrets() {
        AiGenerationTaskDO task = insertTask("req-calls", SUCCEEDED, null);
        AiGenerationCallDO call = AiGenerationCallDO.builder()
                .id(1L).taskId(task.getId()).attemptNo(1).callType(AiGenerationCallDO.TYPE_IMAGE_GENERATION)
                .itemIndex(0).idempotencyKey("k").status(AiGenerationCallDO.STATUS_SUCCEEDED)
                .requestSnapshot("{\"api_key\":\"sk-legacysecret123\",\"prompt\":\"p\"}")
                .responseSnapshot("Bearer legacyBearerToken99")
                .outputSnapshot("{\"urls\":[\"http://u/a.png\"]}")
                .errorMsg("failed key api_key=legacyvalue")
                .resultUrls(List.of("http://u/a.png"))
                .build();
        when(callService.listByTaskId(task.getId())).thenReturn(List.of(call));

        List<AiGenerationCallRespDTO> calls = aiGenerationService.getTaskCalls(task.getId());

        assertEquals(1, calls.size());
        AiGenerationCallRespDTO resp = calls.get(0);
        assertEquals(task.getId(), resp.getTaskId());
        assertEquals(List.of("http://u/a.png"), resp.getResultUrls());
        assertFalse(resp.getRequestSnapshot().contains("sk-legacysecret123"));
        assertTrue(resp.getRequestSnapshot().contains("p"));
        assertFalse(resp.getResponseSnapshot().contains("legacyBearerToken99"));
        assertTrue(resp.getOutputSnapshot().contains("http://u/a.png"));
        assertFalse(resp.getErrorMsg().contains("legacyvalue"));
    }

    @Test
    public void testGetTaskCalls_taskMissingThrows() {
        assertServiceException(() -> aiGenerationService.getTaskCalls(999L), AI_TASK_NOT_EXISTS);
    }

    @Test
    public void testCancelTask_pendingAndRunning() {
        AiGenerationTaskDO pending = insertTask("req-cancel-p", PENDING, null);
        AiGenerationTaskDO running = insertTask("req-cancel-r", RUNNING, null);

        aiGenerationService.cancelTask(pending.getId());
        aiGenerationService.cancelTask(running.getId());

        assertEquals(CANCELED, taskMapper.selectById(pending.getId()).getStatus());
        assertEquals(CANCELED, taskMapper.selectById(running.getId()).getStatus());
    }

    @Test
    public void testCancelTask_terminalRejected() {
        for (Integer status : List.of(SUCCEEDED, FAILED, CANCELED, OUTCOME_UNKNOWN)) {
            AiGenerationTaskDO task = insertTask("req-cancel-" + status, status, null);

            assertServiceException(() -> aiGenerationService.cancelTask(task.getId()), AI_TASK_STATUS_INVALID);
            assertEquals(status, taskMapper.selectById(task.getId()).getStatus());
        }
    }

    @Test
    public void testCancelTask_notExists() {
        assertServiceException(() -> aiGenerationService.cancelTask(999L), AI_TASK_NOT_EXISTS);
    }

    // ========== pollDueTasks ==========

    @Test
    public void testPollDueTasks_redispatchesDuePendingOnly() {
        LocalDateTime now = LocalDateTime.now();
        AiGenerationTaskDO due = insertTask("req-poll-due", PENDING, now.minusSeconds(1));
        insertTask("req-poll-future", PENDING, now.plusMinutes(5));
        insertTask("req-poll-running", RUNNING, now.minusSeconds(1));

        int count = aiGenerationService.pollDueTasks();

        assertEquals(1, count);
        verify(imageExecutor, times(1)).dispatch(due.getId());
        verifyNoMoreInteractions(imageExecutor);
    }

    @Test
    public void testPollDueTasks_convergesTimeoutRunning() {
        AiGenerationTaskDO stale = insertTask("req-poll-stale", RUNNING, null);
        setUpdateTime(stale.getId(), LocalDateTime.now().minusMinutes(11));
        AiGenerationTaskDO fresh = insertTask("req-poll-fresh", RUNNING, null);

        int count = aiGenerationService.pollDueTasks();

        assertEquals(1, count);
        AiGenerationTaskDO loaded = taskMapper.selectById(stale.getId());
        assertEquals(OUTCOME_UNKNOWN, loaded.getStatus());
        assertEquals(AI_GENERATION_TIMEOUT.getMsg(), loaded.getErrorMsg());
        assertEquals(RUNNING, taskMapper.selectById(fresh.getId()).getStatus());
        verify(imageExecutor, never()).dispatch(anyLong());
        verify(callService).markStartedOutcomeUnknownForUnknownTasks(AI_GENERATION_TIMEOUT.getMsg());
    }

    @Test
    public void testPollDueTasks_timeoutLedgerSyncRunsIgnoringTenant() {
        AiGenerationTaskDO stale = insertTask("req-poll-stale-ignore", RUNNING, null);
        setUpdateTime(stale.getId(), LocalDateTime.now().minusMinutes(11));
        AtomicReference<Boolean> ignoreDuringSync = new AtomicReference<>();
        doAnswer(invocation -> {
            ignoreDuringSync.set(TenantContextHolder.isIgnore());
            return null;
        }).when(callService).markStartedOutcomeUnknownForUnknownTasks(anyString());
        TenantContextHolder.setTenantId(null);

        aiGenerationService.pollDueTasks();

        assertEquals(Boolean.TRUE, ignoreDuringSync.get());
    }

    @Test
    public void testPollDueTasks_nothingDue() {
        assertEquals(0, aiGenerationService.pollDueTasks());
        verifyNoInteractions(imageExecutor);
    }

    // ========== 009 retry 超分校验 ==========

    private AiGenerationTaskDO insertFailedTask(String requestId, String tier) {
        AiGenParamsDTO params = new AiGenParamsDTO();
        params.setSizeTier(tier);
        params.setRatio("1:1");
        params.setCount(1);
        AiGenerationTaskDO task = AiGenerationTaskDO.builder()
                .processId(100L).nodeCode("IMAGE_GENERATION").styleId(7L)
                .genType(AiGenTypeEnum.IMAGE.getType()).modelId(MODEL_ID)
                .params(params).promptId(0L).promptSnapshot("snapshot")
                .requestId(requestId).externalTaskId("").status(FAILED)
                .errorMsg("").retryCount(0).nextPollTime(null).build();
        taskMapper.insert(task);
        return task;
    }

    @Test
    public void testRetryTask_4kRejectedWhenUpscaleUnavailable() {
        AiGenerationTaskDO task = insertFailedTask("req-retry-4k", "4K");
        AiGenerationRetryReqDTO req = new AiGenerationRetryReqDTO();
        req.setId(task.getId());

        assertServiceException(() -> aiGenerationService.retryTask(req), AI_PARAM_UNSUPPORTED);

        assertEquals(FAILED, taskMapper.selectById(task.getId()).getStatus());
        verify(imageExecutor, never()).dispatch(anyLong());
    }

    @Test
    public void testRetryTask_4kSuccessWhenUpscaleConfigured() {
        configureUpscale(99L, true, 4);
        AiGenerationTaskDO task = insertFailedTask("req-retry-4k-ok", "4K");
        AiGenerationRetryReqDTO req = new AiGenerationRetryReqDTO();
        req.setId(task.getId());

        aiGenerationService.retryTask(req);

        assertEquals(PENDING, taskMapper.selectById(task.getId()).getStatus());
        verify(imageExecutor, times(1)).dispatch(task.getId());
    }

    @Test
    public void testRetryTask_upscaleModelIdRejected() {
        configureUpscale(MODEL_ID, true, 4);
        AiGenerationTaskDO task = insertFailedTask("req-retry-upscale-model", "1K");
        AiGenerationRetryReqDTO req = new AiGenerationRetryReqDTO();
        req.setId(task.getId());

        assertServiceException(() -> aiGenerationService.retryTask(req), AI_PARAM_UNSUPPORTED);

        assertEquals(FAILED, taskMapper.selectById(task.getId()).getStatus());
    }

    // ========== 009 capability ==========

    private AiGenerationCapabilityRespDTO.SizeTier tier(AiGenerationCapabilityRespDTO cap, String name) {
        return cap.getSizeTiers().stream().filter(t -> t.getTier().equals(name)).findFirst().orElseThrow();
    }

    @Test
    public void testGetCapability_defaultTiers_upscaleUnavailable() {
        AiGenerationCapabilityRespDTO cap = aiGenerationService.getCapability(MODEL_ID);

        assertEquals(4, cap.getMaxCount());
        assertEquals(4, cap.getMaxFactor());
        assertFalse(cap.getUpscaleEnabled());
        assertEquals(5, cap.getRatios().size());
        assertEquals(3, cap.getSizeTiers().size());
        // 1K / 2K 无需超分，恒可选
        assertEquals(1024, tier(cap, "1K").getLongEdge());
        assertEquals(1024, tier(cap, "1K").getGenLongEdge());
        assertEquals(1, tier(cap, "1K").getUpscaleFactor());
        assertTrue(tier(cap, "1K").getAvailable());
        assertEquals(1440, tier(cap, "2K").getGenLongEdge());
        assertEquals(1, tier(cap, "2K").getUpscaleFactor());
        assertTrue(tier(cap, "2K").getAvailable());
        // 4K：genLongEdge=min(3840,1440)=1440，factor=3，超分未配置 → 不可选
        assertEquals(3840, tier(cap, "4K").getLongEdge());
        assertEquals(1440, tier(cap, "4K").getGenLongEdge());
        assertEquals(3, tier(cap, "4K").getUpscaleFactor());
        assertFalse(tier(cap, "4K").getAvailable());
    }

    @Test
    public void testGetCapability_upscaleConfigured_4kAvailable() {
        configureUpscale(99L, true, 4);

        AiGenerationCapabilityRespDTO cap = aiGenerationService.getCapability(MODEL_ID);

        assertTrue(cap.getUpscaleEnabled());
        assertTrue(tier(cap, "4K").getAvailable());
        assertEquals(3, tier(cap, "4K").getUpscaleFactor());
    }

    @Test
    public void testGetCapability_requiredExceedsMaxFactor_4kUnavailable() {
        configureUpscale(99L, true, 2);

        AiGenerationCapabilityRespDTO cap = aiGenerationService.getCapability(MODEL_ID);

        assertTrue(cap.getUpscaleEnabled());
        // required=3 > maxFactor=2 → 不可选；展示倍数为钳制后的 2
        assertFalse(tier(cap, "4K").getAvailable());
        assertEquals(2, tier(cap, "4K").getUpscaleFactor());
    }

    @Test
    public void testGetCapability_disabled_4kUnavailable() {
        configureUpscale(99L, false, 4);

        AiGenerationCapabilityRespDTO cap = aiGenerationService.getCapability(MODEL_ID);

        assertFalse(cap.getUpscaleEnabled());
        assertFalse(tier(cap, "4K").getAvailable());
        assertTrue(tier(cap, "2K").getAvailable());
    }

    // ========== 035 参考图与编辑能力入模 ==========

    @Test
    public void testCreateTask_imageEdit_refMaterialsFillBaseAndMask() {
        mockModelWithCode(MODEL_ID, AiModelTypeEnum.IMAGE.getType(), AiPlatformEnum.TONG_YI.getPlatform(),
                CommonStatusEnum.ENABLE.getStatus(), "wanx2.1-imageedit");
        when(materialService.getMaterialList(List.of(11L, 12L))).thenReturn(List.of(
                MaterialDO.builder().id(11L).fileUrl("https://oss/base.png").build(),
                MaterialDO.builder().id(12L).fileUrl("https://oss/mask.png").build()));
        AiGenParamsDTO params = new AiGenParamsDTO();
        params.setFunction("description_edit_with_mask");
        params.setSeed(9);
        AiGenerationCreateReqDTO req = buildReq("req-edit-mask");
        req.setParams(params);
        req.setRefMaterialIds(List.of(11L, 12L));

        Long id = aiGenerationService.createTask(req);

        AiGenerationTaskDO task = taskMapper.selectById(id);
        assertEquals(PENDING, task.getStatus());
        assertEquals("description_edit_with_mask", task.getParams().getFunction());
        assertEquals("https://oss/base.png", task.getParams().getBaseImageUrl());
        assertEquals("https://oss/mask.png", task.getParams().getMaskImageUrl());
        assertEquals(9, task.getParams().getSeed());
        verify(imageExecutor).dispatch(id);
    }

    @Test
    public void testCreateTask_imageEdit_explicitBaseUrlWins() {
        mockModelWithCode(MODEL_ID, AiModelTypeEnum.IMAGE.getType(), AiPlatformEnum.TONG_YI.getPlatform(),
                CommonStatusEnum.ENABLE.getStatus(), "wanx2.1-imageedit");
        AiGenParamsDTO params = new AiGenParamsDTO();
        params.setFunction("description_edit");
        params.setBaseImageUrl("https://oss/explicit.png");
        AiGenerationCreateReqDTO req = buildReq("req-edit-explicit");
        req.setParams(params);

        Long id = aiGenerationService.createTask(req);

        assertEquals("https://oss/explicit.png", taskMapper.selectById(id).getParams().getBaseImageUrl());
        verify(materialService, never()).getMaterialList(anyCollection());
    }

    @Test
    public void testCreateTask_imageEdit_missingBaseRejected() {
        mockModelWithCode(MODEL_ID, AiModelTypeEnum.IMAGE.getType(), AiPlatformEnum.TONG_YI.getPlatform(),
                CommonStatusEnum.ENABLE.getStatus(), "wanx2.1-imageedit");
        when(materialService.getMaterialList(anyCollection())).thenReturn(List.of());
        AiGenParamsDTO params = new AiGenParamsDTO();
        params.setFunction("description_edit");
        AiGenerationCreateReqDTO req = buildReq("req-edit-missing-base");
        req.setParams(params);
        req.setRefMaterialIds(List.of());

        assertServiceException(() -> aiGenerationService.createTask(req), AI_PARAM_UNSUPPORTED);
        assertEquals(0L, taskMapper.selectCount());
    }

    @Test
    public void testCreateTask_imageEdit_upscaleConfiguredModelIdStillRejected() {
        configureUpscale(MODEL_ID, true, 4);
        mockModelWithCode(MODEL_ID, AiModelTypeEnum.IMAGE.getType(), AiPlatformEnum.TONG_YI.getPlatform(),
                CommonStatusEnum.ENABLE.getStatus(), "wanx2.1-imageedit");
        AiGenParamsDTO params = new AiGenParamsDTO();
        params.setFunction("description_edit");
        params.setBaseImageUrl("https://oss/explicit.png");
        AiGenerationCreateReqDTO req = buildReq("req-edit-upscale-model");
        req.setParams(params);

        assertServiceException(() -> aiGenerationService.createTask(req), AI_PARAM_UNSUPPORTED);
        assertEquals(0L, taskMapper.selectCount());
    }

    @Test
    public void testCreateTask_t2i_negativePromptAndSeedAccepted() {
        mockImageModel();
        AiGenerationCreateReqDTO req = buildReq("req-t2i-neg-seed");
        req.getParams().setNegativePrompt("blurry");
        req.getParams().setSeed(123);

        Long id = aiGenerationService.createTask(req);

        AiGenerationTaskDO task = taskMapper.selectById(id);
        assertEquals("blurry", task.getParams().getNegativePrompt());
        assertEquals(123, task.getParams().getSeed());
    }

    @Test
    public void testCreateTask_video_explicitRefRoles_validatedAndRouted() {
        mockModelWithCode(MODEL_ID, AiModelTypeEnum.VIDEO.getType(), AiPlatformEnum.DOU_BAO.getPlatform(),
                CommonStatusEnum.ENABLE.getStatus(), "doubao-seedance-2-5-260628");
        AiGenerationCreateReqDTO req = buildVideoReq("req-video-ref-roles");
        req.getParams().setRatio("adaptive");
        req.getParams().setRefRoles(List.of("reference_image", "reference_image"));
        req.setRefMaterialIds(List.of(11L, 12L));

        Long id = aiGenerationService.createTask(req);

        assertEquals(PENDING, taskMapper.selectById(id).getStatus());
        verify(videoExecutor).dispatch(id);
    }

    @Test
    public void testCreateTask_video_explicitRefRolesSizeMismatchRejected() {
        mockModelWithCode(MODEL_ID, AiModelTypeEnum.VIDEO.getType(), AiPlatformEnum.DOU_BAO.getPlatform(),
                CommonStatusEnum.ENABLE.getStatus(), "doubao-seedance-2-5-260628");
        AiGenerationCreateReqDTO req = buildVideoReq("req-video-ref-roles-mismatch");
        req.getParams().setRatio("adaptive");
        req.getParams().setRefRoles(List.of("first_frame"));
        req.setRefMaterialIds(List.of(11L, 12L));

        assertServiceException(() -> aiGenerationService.createTask(req), AI_PARAM_UNSUPPORTED);
        assertEquals(0L, taskMapper.selectCount());
    }

    @Test
    public void testCreateTask_video_seedanceNegativePromptUndeclaredRejected() {
        mockModel(MODEL_ID, AiModelTypeEnum.VIDEO.getType(), AiPlatformEnum.DOU_BAO.getPlatform(),
                CommonStatusEnum.ENABLE.getStatus());
        AiGenerationCreateReqDTO req = buildVideoReq("req-video-neg");
        req.getParams().setNegativePrompt("blurry");
        req.setRefMaterialIds(List.of());

        assertServiceException(() -> aiGenerationService.createTask(req), AI_PARAM_UNDECLARED, "negativePrompt");
        assertEquals(0L, taskMapper.selectCount());
    }

    @Test
    public void testCreateTask_video_wan27NegativePromptAndSeedAccepted() {
        mockModel(MODEL_ID, AiModelTypeEnum.VIDEO.getType(), AiPlatformEnum.TONG_YI.getPlatform(),
                CommonStatusEnum.ENABLE.getStatus());
        AiGenerationCreateReqDTO req = buildVideoReq("req-video-wan-neg-seed");
        req.getParams().setNegativePrompt("blurry");
        req.getParams().setSeed(5);
        req.setRefMaterialIds(List.of());

        Long id = aiGenerationService.createTask(req);

        assertEquals(PENDING, taskMapper.selectById(id).getStatus());
    }

    @Test
    public void testCreateTask_video_moreThanTwoRefsWithoutRolesRejected() {
        mockModelWithCode(MODEL_ID, AiModelTypeEnum.VIDEO.getType(), AiPlatformEnum.DOU_BAO.getPlatform(),
                CommonStatusEnum.ENABLE.getStatus(), "doubao-seedance-2-5-260628");
        AiGenerationCreateReqDTO req = buildVideoReq("req-video-3-refs");
        req.getParams().setRatio("adaptive");
        req.setRefMaterialIds(List.of(11L, 12L, 13L));

        assertServiceException(() -> aiGenerationService.createTask(req), AI_PARAM_UNSUPPORTED);
        assertEquals(0L, taskMapper.selectCount());
    }

    @Test
    public void testGetCapability_exposesMatrixMetadata() {
        mockImageModel();

        AiGenerationCapabilityRespDTO cap = aiGenerationService.getCapability(MODEL_ID);

        assertEquals("WANX_21_T2I", cap.getCapabilityId());
        assertEquals("IMAGE_T2I", cap.getCapabilityKind());
        assertTrue(cap.getNegativePromptEnabled());
        assertTrue(cap.getSeedEnabled());
        assertTrue(cap.getFunctions().isEmpty());
        assertTrue(cap.getRefRoles().isEmpty());
    }

    @Test
    public void testGetCapability_imageEditAndVideoRefRoles() {
        mockModelWithCode(MODEL_ID, AiModelTypeEnum.IMAGE.getType(), AiPlatformEnum.TONG_YI.getPlatform(),
                CommonStatusEnum.ENABLE.getStatus(), "wanx2.1-imageedit");
        AiGenerationCapabilityRespDTO edit = aiGenerationService.getCapability(MODEL_ID);
        assertEquals("WANX_21_IMAGE_EDIT", edit.getCapabilityId());
        assertEquals("IMAGE_EDIT", edit.getCapabilityKind());
        assertTrue(edit.getFunctions().contains("description_edit"));
        assertFalse(edit.getNegativePromptEnabled());
        assertTrue(edit.getSeedEnabled());

        mockModelWithCode(MODEL_ID, AiModelTypeEnum.VIDEO.getType(), AiPlatformEnum.TONG_YI.getPlatform(),
                CommonStatusEnum.ENABLE.getStatus(), "wan2.7-i2v-2026-04-25");
        AiGenerationCapabilityRespDTO video = aiGenerationService.getCapability(MODEL_ID);
        assertEquals("BAILIAN_WAN27_I2V", video.getCapabilityId());
        assertEquals("VIDEO_I2V", video.getCapabilityKind());
        assertTrue(video.getRefRoles().stream().anyMatch(r -> "first_frame".equals(r.getRole())));
        assertTrue(video.getNegativePromptEnabled());
        assertTrue(video.getSeedEnabled());
    }

    // ========== 010 视频：create 辅助 / refresh / retry / poll ==========

    private AiGenerationCreateReqDTO buildVideoReq(String requestId) {
        AiGenParamsDTO params = new AiGenParamsDTO();
        params.setRatio("16:9");
        params.setDurationSeconds(5);
        params.setAudioEnabled(false);
        AiGenerationCreateReqDTO req = buildReq(requestId);
        req.setParams(params);
        req.setRefMaterialIds(null);
        req.setGenType(AiGenTypeEnum.VIDEO.getType());
        req.setNodeCode("VIDEO_PRODUCTION");
        return req;
    }

    private AiGenerationTaskDO insertVideoTask(String requestId, Integer status, String externalTaskId,
                                               LocalDateTime nextPollTime) {
        AiGenParamsDTO params = new AiGenParamsDTO();
        params.setDurationSeconds(5);
        params.setRatio("16:9");
        params.setCount(1);
        AiGenerationTaskDO task = AiGenerationTaskDO.builder()
                .processId(100L).nodeCode("VIDEO_PRODUCTION").styleId(7L)
                .genType(AiGenTypeEnum.VIDEO.getType()).modelId(MODEL_ID)
                .params(params).promptId(0L).promptSnapshot("a dress rotating")
                .requestId(requestId).externalTaskId(externalTaskId).status(status)
                .errorMsg("").retryCount(0).nextPollTime(nextPollTime).build();
        taskMapper.insert(task);
        return task;
    }

    private RLock mockPollLock(boolean acquired) {
        RLock lock = mock(RLock.class);
        when(redissonClient.getLock(anyString())).thenReturn(lock);
        when(lock.tryLock()).thenReturn(acquired);
        when(lock.isHeldByCurrentThread()).thenReturn(acquired);
        return lock;
    }

    private VideoGenerationAdapter mockVideoAdapter() {
        mockModel(MODEL_ID, AiModelTypeEnum.VIDEO.getType(), AiPlatformEnum.DOU_BAO.getPlatform(),
                CommonStatusEnum.ENABLE.getStatus());
        VideoGenerationAdapter adapter = mock(VideoGenerationAdapter.class);
        when(adapterRouter.get(AiPlatformEnum.DOU_BAO.getPlatform())).thenReturn(adapter);
        when(contextBuilder.build(any())).thenReturn(GenerationContext.builder().modelId(MODEL_ID).build());
        return adapter;
    }

    @Test
    public void testRefreshTask_video_running_queriesButDoesNotReschedule() {
        LocalDateTime fixedPoll = LocalDateTime.of(2026, 11, 15, 10, 0, 0);
        AiGenerationTaskDO task = insertVideoTask("req-refresh-video", RUNNING, "ext-1", fixedPoll);
        mockPollLock(true);
        VideoGenerationAdapter adapter = mockVideoAdapter();
        when(adapter.query(eq("ext-1"), any()))
                .thenReturn(new VideoGenerationAdapter.QueryResult(VideoGenerationAdapter.Status.RUNNING, List.of(), null));

        AiGenerationRespDTO resp = aiGenerationService.refreshTask(task.getId());

        assertEquals(RUNNING, resp.getStatus());
        verify(adapter).query(eq("ext-1"), any());
        // 刷新不改轮询节奏：next_poll_time 原样保留
        assertEquals(fixedPoll, taskMapper.selectById(task.getId()).getNextPollTime());
        verifyNoInteractions(resultService);
    }

    @Test
    public void testRefreshTask_video_succeeded_transfers() {
        AiGenerationTaskDO task = insertVideoTask("req-refresh-video-ok", RUNNING, "ext-1", null);
        mockPollLock(true);
        VideoGenerationAdapter adapter = mockVideoAdapter();
        when(adapter.query(eq("ext-1"), any())).thenReturn(new VideoGenerationAdapter.QueryResult(
                VideoGenerationAdapter.Status.SUCCEEDED, List.of("https://v.mp4"), null));

        aiGenerationService.refreshTask(task.getId());

        verify(resultService).transferAndWriteBack(any(), eq(List.of("https://v.mp4")));
        verify(resultService, never()).markFailed(anyLong(), anyString());
    }

    @Test
    public void testRefreshTask_video_failed_marksFailed() {
        AiGenerationTaskDO task = insertVideoTask("req-refresh-video-fail", RUNNING, "ext-1", null);
        mockPollLock(true);
        VideoGenerationAdapter adapter = mockVideoAdapter();
        when(adapter.query(eq("ext-1"), any())).thenReturn(new VideoGenerationAdapter.QueryResult(
                VideoGenerationAdapter.Status.FAILED, List.of(), "任务状态 failed"));

        aiGenerationService.refreshTask(task.getId());

        verify(resultService).markFailed(task.getId(), "任务状态 failed");
        verify(resultService, never()).transferAndWriteBack(any(), anyList());
    }

    @Test
    public void testRefreshTask_video_queryThrows_swallowsAndDoesNotReschedule() {
        LocalDateTime fixedPoll = LocalDateTime.of(2026, 11, 15, 10, 0, 0);
        AiGenerationTaskDO task = insertVideoTask("req-refresh-video-ex", RUNNING, "ext-1", fixedPoll);
        mockPollLock(true);
        VideoGenerationAdapter adapter = mockVideoAdapter();
        when(adapter.query(eq("ext-1"), any())).thenThrow(new RuntimeException("ark 500"));

        AiGenerationRespDTO resp = aiGenerationService.refreshTask(task.getId());

        // 查询异常被吞掉，返回本地状态；刷新不退避、不置失败
        assertEquals(RUNNING, resp.getStatus());
        assertEquals(fixedPoll, taskMapper.selectById(task.getId()).getNextPollTime());
        verifyNoInteractions(resultService);
    }

    @Test
    public void testRefreshTask_video_lockBusy_returnsLocalNoQuery() {
        AiGenerationTaskDO task = insertVideoTask("req-refresh-video-lock", RUNNING, "ext-1", null);
        mockPollLock(false);

        AiGenerationRespDTO resp = aiGenerationService.refreshTask(task.getId());

        assertEquals(RUNNING, resp.getStatus());
        verifyNoInteractions(adapterRouter, contextBuilder, resultService);
    }

    @Test
    public void testRefreshTask_video_pending_returnsLocalNoQuery() {
        AiGenerationTaskDO task = insertVideoTask("req-refresh-video-pending", PENDING, "", null);

        AiGenerationRespDTO resp = aiGenerationService.refreshTask(task.getId());

        assertEquals(PENDING, resp.getStatus());
        verifyNoInteractions(adapterRouter, contextBuilder, resultService);
    }

    @Test
    public void testRefreshTask_video_blankExternalId_returnsLocalNoQuery() {
        AiGenerationTaskDO task = insertVideoTask("req-refresh-video-noid", RUNNING, "", null);

        AiGenerationRespDTO resp = aiGenerationService.refreshTask(task.getId());

        assertEquals(RUNNING, resp.getStatus());
        verifyNoInteractions(adapterRouter, contextBuilder, resultService);
    }

    @Test
    public void testRetryTask_video_failedToPending_dispatchVideoExecutor() {
        AiGenerationTaskDO task = insertVideoTask("req-retry-video", FAILED, "ext-1", null);
        AiGenerationRetryReqDTO req = new AiGenerationRetryReqDTO();
        req.setId(task.getId());

        aiGenerationService.retryTask(req);

        assertEquals(PENDING, taskMapper.selectById(task.getId()).getStatus());
        verify(videoExecutor, times(1)).dispatch(task.getId());
        verify(imageExecutor, never()).dispatch(anyLong());
    }

    @Test
    public void testPollDueTasks_video_dueRunning_reschedulesOnRunning() {
        LocalDateTime now = LocalDateTime.now();
        AiGenerationTaskDO task = insertVideoTask("req-poll-video-run", RUNNING, "ext-1", now.minusSeconds(1));
        mockPollLock(true);
        VideoGenerationAdapter adapter = mockVideoAdapter();
        when(adapter.query(eq("ext-1"), any()))
                .thenReturn(new VideoGenerationAdapter.QueryResult(VideoGenerationAdapter.Status.RUNNING, List.of(), null));

        aiGenerationService.pollDueTasks();

        // job 轮询 RUNNING → 退避更新 next_poll_time 到未来
        assertTrue(taskMapper.selectById(task.getId()).getNextPollTime().isAfter(now));
        verifyNoInteractions(resultService);
    }

    @Test
    public void testPollDueTasks_video_succeeded_transfersAndCounts() {
        LocalDateTime now = LocalDateTime.now();
        AiGenerationTaskDO task = insertVideoTask("req-poll-video-ok", RUNNING, "ext-1", now.minusSeconds(1));
        mockPollLock(true);
        VideoGenerationAdapter adapter = mockVideoAdapter();
        when(adapter.query(eq("ext-1"), any())).thenReturn(new VideoGenerationAdapter.QueryResult(
                VideoGenerationAdapter.Status.SUCCEEDED, List.of("https://v.mp4"), null));

        int count = aiGenerationService.pollDueTasks();

        assertEquals(1, count);
        verify(resultService).transferAndWriteBack(any(), eq(List.of("https://v.mp4")));
    }

    @Test
    public void testPollDueTasks_video_queryThrows_reschedulesNoTerminalChange() {
        LocalDateTime now = LocalDateTime.now();
        AiGenerationTaskDO task = insertVideoTask("req-poll-video-ex", RUNNING, "ext-1", now.minusSeconds(1));
        mockPollLock(true);
        VideoGenerationAdapter adapter = mockVideoAdapter();
        when(adapter.query(eq("ext-1"), any())).thenThrow(new RuntimeException("ark 500"));

        aiGenerationService.pollDueTasks();

        // 查询异常：退避重试，不改终态、不置失败
        assertEquals(RUNNING, taskMapper.selectById(task.getId()).getStatus());
        assertTrue(taskMapper.selectById(task.getId()).getNextPollTime().isAfter(now));
        verifyNoInteractions(resultService);
    }

    @Test
    public void testPollDueTasks_video_lockBusy_skips() {
        LocalDateTime now = LocalDateTime.now();
        AiGenerationTaskDO task = insertVideoTask("req-poll-video-lock", RUNNING, "ext-1", now.minusSeconds(1));
        mockPollLock(false);

        aiGenerationService.pollDueTasks();

        assertEquals(RUNNING, taskMapper.selectById(task.getId()).getStatus());
        verifyNoInteractions(adapterRouter, contextBuilder, resultService);
    }

    @Test
    public void testPollDueTasks_video_timeoutConverges() {
        AiGenerationTaskDO stale = insertVideoTask("req-poll-video-stale", RUNNING, "ext-1", null);
        setCreateTime(stale.getId(), LocalDateTime.now().minusMinutes(31));

        int count = aiGenerationService.pollDueTasks();

        assertEquals(1, count);
        AiGenerationTaskDO loaded = taskMapper.selectById(stale.getId());
        assertEquals(OUTCOME_UNKNOWN, loaded.getStatus());
        assertEquals(AI_GENERATION_TIMEOUT.getMsg(), loaded.getErrorMsg());
        verifyNoInteractions(adapterRouter);
        verify(callService).markStartedOutcomeUnknownForUnknownTasks(AI_GENERATION_TIMEOUT.getMsg());
    }

}