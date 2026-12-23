package cn.iocoder.flymo.module.flymoo.service.aigeneration;

import cn.iocoder.flymo.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.flymo.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.flymo.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.flymo.module.ai.service.model.AiModelService;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenParamsDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationCallDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationPlanDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationTaskDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.material.MaterialDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationPlanMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationTaskMapper;
import cn.iocoder.flymo.module.flymoo.enums.AiGenTypeEnum;
import cn.iocoder.flymo.module.flymoo.enums.AiGenerationStatusEnum;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.capability.ModelCapabilityMatrix;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.imageedit.BailianImageEditClient;
import cn.iocoder.flymo.module.flymoo.service.material.MaterialService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import com.alibaba.cloud.ai.dashscope.image.DashScopeImageOptions;
import org.springframework.ai.image.Image;
import org.springframework.ai.image.ImageGeneration;
import org.springframework.ai.image.ImageModel;
import org.springframework.ai.image.ImageOptions;
import org.springframework.ai.image.ImagePrompt;
import org.springframework.ai.image.ImageResponse;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * {@link AiImageGenerationExecutor} 的单元测试：CAS 抢占唯一执行者、线程池拒绝回退、
 * mock ImageModel 成功/失败、租户上下文、密钥脱敏
 */
public class AiImageGenerationExecutorTest extends BaseMockitoUnitTest {

    private static final Long TASK_ID = 500L;
    private static final Long MODEL_ID = 66L;
    private static final Integer PENDING = AiGenerationStatusEnum.PENDING.getStatus();
    private static final Integer RUNNING = AiGenerationStatusEnum.RUNNING.getStatus();

    @InjectMocks
    private AiImageGenerationExecutor executor;

    @Mock
    private AiModelService aiModelService;
    @Mock
    private AiGenerationResultService resultService;
    @Mock
    private AiGenerationTaskMapper taskMapper;
    @Mock
    private AiGenerationCallService callService;
    @Mock
    private AiGenerationPlanMapper planMapper;
    @Mock
    private ThreadPoolTaskExecutor pool;
    @Mock
    private AiImageSizeCalculator sizeCalculator;
    @Mock
    private ImageModel imageModel;
    @Mock
    private MaterialService materialService;
    @Mock
    private ImageUpscaler imageUpscaler;
    @Mock
    private ModelCapabilityMatrix capabilityMatrix;
    @Mock
    private BailianImageEditClient imageEditClient;

    @BeforeEach
    public void stubUpscalePassthrough() {
        // 默认 factor=1 原样返回（真实超分器对 factor<=1 零远端调用，见 BailianImageUpscalerTest）
        lenient().when(imageUpscaler.upscale(any(), anyList(), anyInt()))
                .thenAnswer(invocation -> invocation.getArgument(1));
        lenient().when(callService.startCall(any(), anyString(), anyInt(), anyString(),
                        nullable(String.class), nullable(String.class), nullable(String.class), any()))
                .thenReturn(AiGenerationCallDO.builder().id(900L).status(AiGenerationCallDO.STATUS_STARTED).build());
        lenient().when(callService.findReusableImageUrls(anyLong())).thenReturn(null);
        lenient().when(callService.findReusableImageEditUrls(anyLong())).thenReturn(null);
    }

    private AiGenerationTaskDO buildTask() {
        AiGenParamsDTO params = new AiGenParamsDTO();
        params.setSizeTier("1K");
        params.setRatio("3:4");
        params.setCount(2);
        AiGenerationTaskDO task = AiGenerationTaskDO.builder()
                .id(TASK_ID).processId(100L).nodeCode("IMAGE_GENERATION").styleId(7L)
                .genType(AiGenTypeEnum.IMAGE.getType()).modelId(MODEL_ID)
                .params(params).promptId(0L).promptSnapshot("a white dress")
                .requestId("req-1").status(RUNNING).retryCount(0).build();
        task.setTenantId(9L);
        return task;
    }

    private void mockModelAndSize() {
        when(aiModelService.getModel(MODEL_ID)).thenReturn(AiModelDO.builder()
                .id(MODEL_ID).model("wanx2.1-t2i-plus").build());
        when(aiModelService.getImageModel(MODEL_ID)).thenReturn(imageModel);
        when(sizeCalculator.calculate(any())).thenReturn(new AiImageSizeCalculator.Plan(768, 1024, 1));
    }

    /** 抢占成功 + 投递，返回线程池实际收到的任务，供测试同步执行 */
    private Runnable dispatchAndCapture() {
        when(taskMapper.casStatus(TASK_ID, PENDING, RUNNING)).thenReturn(true);
        executor.dispatch(TASK_ID);
        ArgumentCaptor<Runnable> captor = ArgumentCaptor.forClass(Runnable.class);
        verify(pool).execute(captor.capture());
        return captor.getValue();
    }

    // ========== dispatch ==========

    @Test
    public void testDispatch_casWinner_submitsOnce() {
        when(taskMapper.casStatus(TASK_ID, PENDING, RUNNING)).thenReturn(true);

        executor.dispatch(TASK_ID);

        verify(taskMapper, times(1)).casStatus(TASK_ID, PENDING, RUNNING);
        verify(pool, times(1)).execute(any(Runnable.class));
        verify(taskMapper, never()).revertToPending(anyLong(), any());
    }

    @Test
    public void testDispatch_casLoser_doesNotSubmit() {
        when(taskMapper.casStatus(TASK_ID, PENDING, RUNNING)).thenReturn(false);

        executor.dispatch(TASK_ID);

        verifyNoInteractions(pool);
        verify(taskMapper, never()).revertToPending(anyLong(), any());
    }

    @Test
    public void testDispatch_concurrentDispatch_onlyOneWinner() {
        // 条件 UPDATE 只命中一次：第二次投递直接返回
        when(taskMapper.casStatus(TASK_ID, PENDING, RUNNING)).thenReturn(true, false);

        executor.dispatch(TASK_ID);
        executor.dispatch(TASK_ID);

        verify(pool, times(1)).execute(any(Runnable.class));
    }

    @Test
    public void testDispatch_poolRejected_revertsToPending() {
        when(taskMapper.casStatus(TASK_ID, PENDING, RUNNING)).thenReturn(true);
        doThrow(new TaskRejectedException("queue full")).when(pool).execute(any(Runnable.class));

        executor.dispatch(TASK_ID);

        ArgumentCaptor<LocalDateTime> captor = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(taskMapper).revertToPending(eq(TASK_ID), captor.capture());
        // 回退到 now+30s，交恢复扫描重投，不置失败
        assertTrue(captor.getValue().isAfter(LocalDateTime.now().plusSeconds(20)));
        assertTrue(captor.getValue().isBefore(LocalDateTime.now().plusSeconds(40)));
        verifyNoInteractions(resultService);
    }

    // ========== run ==========

    @Test
    public void testRun_success_transfersResultUrls() {
        AiGenerationTaskDO task = buildTask();
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        mockModelAndSize();
        when(imageModel.call(any(ImagePrompt.class))).thenReturn(new ImageResponse(List.of(
                new ImageGeneration(new Image("https://dashscope/a.png", null)),
                new ImageGeneration(new Image("https://dashscope/b.png", null)))));

        dispatchAndCapture().run();

        ArgumentCaptor<ImagePrompt> promptCaptor = ArgumentCaptor.forClass(ImagePrompt.class);
        verify(imageModel).call(promptCaptor.capture());
        ImageOptions options = promptCaptor.getValue().getOptions();
        assertEquals("wanx2.1-t2i-plus", options.getModel());
        assertEquals(2, options.getN());
        assertEquals(768, options.getWidth());
        assertEquals(1024, options.getHeight());
        assertEquals("a white dress", promptCaptor.getValue().getInstructions().get(0).getText());
        verify(resultService).transferAndWriteBack(task, List.of("https://dashscope/a.png", "https://dashscope/b.png"));
        verify(resultService, never()).markFailed(anyLong(), anyString());
    }

    @Test
    public void testRun_restoresTenantContextForAsyncThread() {
        AiGenerationTaskDO task = buildTask();
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        mockModelAndSize();
        AtomicReference<Long> tenantDuringCall = new AtomicReference<>();
        when(imageModel.call(any(ImagePrompt.class))).thenAnswer(invocation -> {
            tenantDuringCall.set(TenantContextHolder.getTenantId());
            return new ImageResponse(List.of(new ImageGeneration(new Image("https://dashscope/a.png", null))));
        });
        TenantContextHolder.setTenantId(null);

        dispatchAndCapture().run();

        assertEquals(9L, tenantDuringCall.get());
        // 执行完恢复原上下文，不污染线程池复用的线程
        assertNull(TenantContextHolder.getTenantId());
    }

    @Test
    public void testRun_imageModelThrows_marksOutcomeUnknown() {
        AiGenerationTaskDO task = buildTask();
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        mockModelAndSize();
        when(imageModel.call(any(ImagePrompt.class))).thenThrow(new IllegalStateException("dashscope 500"));

        dispatchAndCapture().run();

        verify(resultService).markOutcomeUnknown(TASK_ID, "dashscope 500");
        verify(resultService, never()).markFailed(anyLong(), anyString());
        verify(resultService, never()).transferAndWriteBack(any(), anyList());
    }

    @Test
    public void testRun_emptyResult_marksOutcomeUnknown() {
        AiGenerationTaskDO task = buildTask();
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        mockModelAndSize();
        when(imageModel.call(any(ImagePrompt.class))).thenReturn(new ImageResponse(List.of()));

        dispatchAndCapture().run();

        verify(resultService).markOutcomeUnknown(eq(TASK_ID), anyString());
        verify(resultService, never()).markFailed(anyLong(), anyString());
        verify(resultService, never()).transferAndWriteBack(any(), anyList());
    }

    @Test
    public void testRun_getImageModelThrows_marksFailed() {
        AiGenerationTaskDO task = buildTask();
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        when(aiModelService.getModel(MODEL_ID)).thenReturn(AiModelDO.builder().id(MODEL_ID).model("m").build());
        when(aiModelService.getImageModel(MODEL_ID)).thenThrow(new IllegalStateException("no api key"));

        dispatchAndCapture().run();

        verify(resultService).markFailed(TASK_ID, "no api key");
    }

    @Test
    public void testRun_taskMissing_noop() {
        when(taskMapper.selectById(TASK_ID)).thenReturn(null);

        dispatchAndCapture().run();

        verifyNoInteractions(resultService);
        verifyNoInteractions(aiModelService);
    }

    @Test
    public void testRun_transferThrows_marksFailed() {
        AiGenerationTaskDO task = buildTask();
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        mockModelAndSize();
        when(imageModel.call(any(ImagePrompt.class))).thenReturn(new ImageResponse(List.of(
                new ImageGeneration(new Image("https://dashscope/a.png", null)))));
        doThrow(new IllegalStateException("download failed")).when(resultService)
                .transferAndWriteBack(any(), anyList());

        dispatchAndCapture().run();

        verify(resultService).markFailed(TASK_ID, "download failed");
    }

    // ========== P0 计划审批门禁 / 调用账本 / 复用 ==========

    @Test
    public void testDispatch_planNotApproved_doesNotSubmit() {
        AiGenerationTaskDO task = buildTask();
        task.setPlanId(900L);
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        when(planMapper.selectById(900L)).thenReturn(AiGenerationPlanDO.builder()
                .id(900L).status(AiGenerationPlanDO.STATUS_PENDING_APPROVAL).build());

        executor.dispatch(TASK_ID);

        verify(taskMapper, never()).casStatus(anyLong(), any(), any());
        verifyNoInteractions(pool);
    }

    @Test
    public void testDispatch_planApproved_submits() {
        AiGenerationTaskDO task = buildTask();
        task.setPlanId(900L);
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        when(planMapper.selectById(900L)).thenReturn(AiGenerationPlanDO.builder()
                .id(900L).status(AiGenerationPlanDO.STATUS_APPROVED).build());
        when(taskMapper.casStatus(TASK_ID, PENDING, RUNNING)).thenReturn(true);

        executor.dispatch(TASK_ID);

        verify(pool).execute(any(Runnable.class));
    }

    @Test
    public void testRun_unapprovedPlanRejectedBeforeAnyPaidCall() {
        AiGenerationTaskDO task = buildTask();
        task.setPlanId(900L);
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        // dispatch 时已审批放行，run 兜底校验时计划变为未审批（模拟审批后回滚/篡改窗口）
        when(planMapper.selectById(900L)).thenReturn(
                AiGenerationPlanDO.builder().id(900L).status(AiGenerationPlanDO.STATUS_APPROVED).build(),
                AiGenerationPlanDO.builder().id(900L).status(AiGenerationPlanDO.STATUS_PENDING_APPROVAL).build());

        dispatchAndCapture().run();

        verify(resultService).markFailed(TASK_ID, "生成计划未审批");
        verifyNoInteractions(aiModelService);
        verifyNoInteractions(imageModel);
        verify(callService, never()).startCall(any(), anyString(), anyInt(), anyString(), any(), any(), any(), any());
    }

    @Test
    public void testRun_planCheckAndRejectRunInTaskTenantContext() {
        AiGenerationTaskDO task = buildTask();
        task.setPlanId(900L);
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        AtomicInteger checks = new AtomicInteger();
        AtomicReference<Long> tenantDuringPlanCheck = new AtomicReference<>();
        when(planMapper.selectById(900L)).thenAnswer(invocation -> {
            if (checks.incrementAndGet() == 1) {
                return AiGenerationPlanDO.builder().id(900L)
                        .status(AiGenerationPlanDO.STATUS_APPROVED).build();
            }
            tenantDuringPlanCheck.set(TenantContextHolder.getTenantId());
            return AiGenerationPlanDO.builder().id(900L)
                    .status(AiGenerationPlanDO.STATUS_PENDING_APPROVAL).build();
        });
        AtomicReference<Long> tenantDuringMarkFailed = new AtomicReference<>();
        doAnswer(invocation -> {
            tenantDuringMarkFailed.set(TenantContextHolder.getTenantId());
            return null;
        }).when(resultService).markFailed(eq(TASK_ID), anyString());
        TenantContextHolder.setTenantId(null);

        dispatchAndCapture().run();

        assertEquals(9L, tenantDuringPlanCheck.get());
        assertEquals(9L, tenantDuringMarkFailed.get());
        assertNull(TenantContextHolder.getTenantId());
    }

    @Test
    public void testRun_startedLedgerBeforePaidCallAndSucceedAfter() {
        AiGenerationTaskDO task = buildTask();
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        mockModelAndSize();
        when(imageModel.call(any(ImagePrompt.class))).thenReturn(new ImageResponse(List.of(
                new ImageGeneration(new Image("https://dashscope/a.png", null)))));

        dispatchAndCapture().run();

        org.mockito.InOrder inOrder = inOrder(callService, imageModel);
        ArgumentCaptor<Object> snapshot = ArgumentCaptor.forClass(Object.class);
        inOrder.verify(callService).startCall(eq(task), eq(AiGenerationCallDO.TYPE_IMAGE_GENERATION), eq(0),
                eq("task:" + TASK_ID + ":img:1:0"), isNull(), eq("wanx2.1-t2i-plus"), eq(""),
                snapshot.capture());
        inOrder.verify(imageModel).call(any(ImagePrompt.class));
        inOrder.verify(callService).markSucceeded(eq(900L), eq(""), any(), any(),
                eq(List.of("https://dashscope/a.png")));
        verify(callService, never()).markFailed(anyLong(), any(), anyString());
        verify(callService, never()).markOutcomeUnknown(anyLong(), any(), anyString());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void testRun_requestSnapshotContainsOrderedRefUrlsAndRoles() {
        AiGenerationTaskDO task = buildTask();
        task.setRefMaterialIds(List.of(11L, 12L));
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        mockModelAndSize();
        when(materialService.getMaterialList(List.of(11L, 12L))).thenReturn(List.of(
                MaterialDO.builder().id(11L).fileUrl("https://oss/ref-1.png").build(),
                MaterialDO.builder().id(12L).fileUrl("https://oss/ref-2.png").build()));
        when(imageModel.call(any(ImagePrompt.class))).thenReturn(new ImageResponse(List.of(
                new ImageGeneration(new Image("https://dashscope/a.png", null)))));

        dispatchAndCapture().run();

        ArgumentCaptor<Object> snapshot = ArgumentCaptor.forClass(Object.class);
        verify(callService).startCall(eq(task), eq(AiGenerationCallDO.TYPE_IMAGE_GENERATION), eq(0),
                eq("task:" + TASK_ID + ":img:1:0"), isNull(), eq("wanx2.1-t2i-plus"), eq(""),
                snapshot.capture());
        Map<String, Object> map = (Map<String, Object>) snapshot.getValue();
        List<Map<String, Object>> refs = (List<Map<String, Object>>) map.get("refImages");
        assertNotNull(refs);
        assertEquals(2, refs.size());
        assertEquals(0, refs.get(0).get("order"));
        assertEquals("reference", refs.get(0).get("role"));
        assertEquals(11L, refs.get(0).get("materialId"));
        assertEquals("https://oss/ref-1.png", refs.get(0).get("url"));
        assertEquals(1, refs.get(1).get("order"));
        assertEquals("reference", refs.get(1).get("role"));
        assertEquals(12L, refs.get(1).get("materialId"));
        assertEquals("https://oss/ref-2.png", refs.get(1).get("url"));
    }

    @Test
    public void testRun_imageModelThrows_marksCallOutcomeUnknown() {
        AiGenerationTaskDO task = buildTask();
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        mockModelAndSize();
        when(imageModel.call(any(ImagePrompt.class))).thenThrow(new IllegalStateException("dashscope 500"));

        dispatchAndCapture().run();

        verify(callService).markOutcomeUnknown(900L, null, "dashscope 500");
        verify(callService, never()).markSucceeded(anyLong(), any(), any(), any(), anyList());
        verify(callService, never()).markFailed(anyLong(), any(), anyString());
    }

    @Test
    public void testRun_emptyResult_marksCallOutcomeUnknown() {
        AiGenerationTaskDO task = buildTask();
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        mockModelAndSize();
        when(imageModel.call(any(ImagePrompt.class))).thenReturn(new ImageResponse(List.of()));

        dispatchAndCapture().run();

        verify(callService).markOutcomeUnknown(eq(900L), any(), eq("AI 生图未返回结果 URL"));
        verify(callService, never()).markSucceeded(anyLong(), any(), any(), any(), anyList());
    }

    @Test
    public void testRun_reusableImageResult_skipsPaidCall() {
        AiGenerationTaskDO task = buildTask();
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        mockModelAndSize();
        when(callService.findReusableImageUrls(TASK_ID)).thenReturn(List.of("https://reuse/a.png"));

        dispatchAndCapture().run();

        verifyNoInteractions(imageModel);
        verify(callService, never()).startCall(any(), anyString(), anyInt(), anyString(), any(), any(), any(), any());
        verify(imageUpscaler).upscale(task, List.of("https://reuse/a.png"), 1);
        verify(resultService).transferAndWriteBack(task, List.of("https://reuse/a.png"));
    }

    // ========== 009 超分接入 ==========

    @Test
    public void testRun_factor3_upscalesThenTransfersUpscaledUrls() {
        AiGenerationTaskDO task = buildTask();
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        when(aiModelService.getModel(MODEL_ID)).thenReturn(AiModelDO.builder()
                .id(MODEL_ID).model("wanx2.1-t2i-plus").build());
        when(aiModelService.getImageModel(MODEL_ID)).thenReturn(imageModel);
        when(sizeCalculator.calculate(any())).thenReturn(new AiImageSizeCalculator.Plan(1440, 808, 3));
        when(imageModel.call(any(ImagePrompt.class))).thenReturn(new ImageResponse(List.of(
                new ImageGeneration(new Image("https://dashscope/a.png", null)))));
        when(imageUpscaler.upscale(eq(task), eq(List.of("https://dashscope/a.png")), eq(3)))
                .thenReturn(List.of("https://dashscope/a-4k.png"));

        dispatchAndCapture().run();

        // 先超分再转存超分后的 URL（不是原图）
        verify(imageUpscaler).upscale(task, List.of("https://dashscope/a.png"), 3);
        verify(resultService).transferAndWriteBack(task, List.of("https://dashscope/a-4k.png"));
        verify(resultService, never()).markFailed(anyLong(), anyString());
    }

    @Test
    public void testRun_factor1_upscalePassthroughTransfersOriginalUrls() {
        AiGenerationTaskDO task = buildTask();
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        mockModelAndSize();
        when(imageModel.call(any(ImagePrompt.class))).thenReturn(new ImageResponse(List.of(
                new ImageGeneration(new Image("https://dashscope/a.png", null)))));

        dispatchAndCapture().run();

        // factor=1：超分器原样返回（零远端调用由 BailianImageUpscalerTest 保证），转存原图
        verify(imageUpscaler).upscale(task, List.of("https://dashscope/a.png"), 1);
        verify(resultService).transferAndWriteBack(task, List.of("https://dashscope/a.png"));
    }

    @Test
    public void testRun_upscaleThrows_marksFailedNoTransfer() {
        AiGenerationTaskDO task = buildTask();
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        when(aiModelService.getModel(MODEL_ID)).thenReturn(AiModelDO.builder()
                .id(MODEL_ID).model("wanx2.1-t2i-plus").build());
        when(aiModelService.getImageModel(MODEL_ID)).thenReturn(imageModel);
        when(sizeCalculator.calculate(any())).thenReturn(new AiImageSizeCalculator.Plan(1440, 808, 3));
        when(imageModel.call(any(ImagePrompt.class))).thenReturn(new ImageResponse(List.of(
                new ImageGeneration(new Image("https://dashscope/a.png", null)))));
        when(imageUpscaler.upscale(eq(task), anyList(), eq(3)))
                .thenThrow(new IllegalStateException("超分阶段：任务状态 FAILED"));

        dispatchAndCapture().run();

        // 超分失败 → markFailed（error_msg 标注超分阶段），不转存、不落素材
        verify(resultService).markFailed(TASK_ID, "超分阶段：任务状态 FAILED");
        verify(resultService, never()).transferAndWriteBack(any(), anyList());
    }


    @Test
    public void testRun_t2iForwardsNegativePromptAndSeed() {
        AiGenerationTaskDO task = buildTask();
        task.getParams().setNegativePrompt("blurry");
        task.getParams().setSeed(42);
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        mockModelAndSize();
        when(imageModel.call(any(ImagePrompt.class))).thenReturn(new ImageResponse(List.of(
                new ImageGeneration(new Image("https://dashscope/a.png", null)))));

        dispatchAndCapture().run();

        ArgumentCaptor<ImagePrompt> promptCaptor = ArgumentCaptor.forClass(ImagePrompt.class);
        verify(imageModel).call(promptCaptor.capture());
        DashScopeImageOptions options = (DashScopeImageOptions) promptCaptor.getValue().getOptions();
        assertEquals("blurry", options.getNegativePrompt());
        assertEquals(42, options.getSeed());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void testRun_t2iRequestSnapshotRecordsNegativePromptAndSeed() {
        AiGenerationTaskDO task = buildTask();
        task.getParams().setNegativePrompt("blurry");
        task.getParams().setSeed(42);
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        mockModelAndSize();
        when(imageModel.call(any(ImagePrompt.class))).thenReturn(new ImageResponse(List.of(
                new ImageGeneration(new Image("https://dashscope/a.png", null)))));

        dispatchAndCapture().run();

        ArgumentCaptor<Object> snapshot = ArgumentCaptor.forClass(Object.class);
        verify(callService).startCall(eq(task), eq(AiGenerationCallDO.TYPE_IMAGE_GENERATION), eq(0),
                eq("task:" + TASK_ID + ":img:1:0"), isNull(), eq("wanx2.1-t2i-plus"), eq(""),
                snapshot.capture());
        Map<String, Object> map = (Map<String, Object>) snapshot.getValue();
        assertEquals("blurry", map.get("negativePrompt"));
        assertEquals(42, map.get("seed"));
    }

    @Test
    public void testRun_imageEditRoutesToEditClientWithoutSizeOrUpscaler() {
        AiGenerationTaskDO task = buildTask();
        task.getParams().setFunction("description_edit");
        task.getParams().setBaseImageUrl("https://oss/base.png");
        AiModelDO model = AiModelDO.builder().id(MODEL_ID).model("wanx2.1-imageedit").build();
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        when(aiModelService.getModel(MODEL_ID)).thenReturn(model);
        when(capabilityMatrix.resolveImageEdit("wanx2.1-imageedit"))
                .thenReturn(new ModelCapabilityMatrix().resolveImageEdit("wanx2.1-imageedit"));
        when(imageEditClient.requestSnapshot(task, "wanx2.1-imageedit")).thenReturn(Map.of("function", "description_edit"));
        when(imageEditClient.edit(task, "wanx2.1-imageedit"))
                .thenReturn(List.of("https://dashscope/edit.png"));

        dispatchAndCapture().run();

        verify(aiModelService, never()).getImageModel(anyLong());
        verifyNoInteractions(sizeCalculator);
        verify(imageEditClient).edit(task, "wanx2.1-imageedit");
        verify(callService).startCall(eq(task), eq(AiGenerationCallDO.TYPE_IMAGE_EDIT), eq(0),
                eq("task:" + TASK_ID + ":edit:1:0"), isNull(), eq("wanx2.1-imageedit"), eq(""),
                any());
        verify(callService).markSucceeded(eq(900L), eq(""), any(), any(),
                eq(List.of("https://dashscope/edit.png")));
        verify(imageUpscaler, never()).upscale(any(), anyList(), anyInt());
        verify(resultService).transferAndWriteBack(task, List.of("https://dashscope/edit.png"));
    }

    @Test
    public void testRun_imageEditReusableResult_skipsPaidCall() {
        AiGenerationTaskDO task = buildTask();
        task.getParams().setFunction("description_edit");
        task.getParams().setBaseImageUrl("https://oss/base.png");
        AiModelDO model = AiModelDO.builder().id(MODEL_ID).model("wanx2.1-imageedit").build();
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        when(aiModelService.getModel(MODEL_ID)).thenReturn(model);
        when(capabilityMatrix.resolveImageEdit("wanx2.1-imageedit"))
                .thenReturn(new ModelCapabilityMatrix().resolveImageEdit("wanx2.1-imageedit"));
        when(callService.findReusableImageEditUrls(TASK_ID)).thenReturn(List.of("https://reuse/edit.png"));

        dispatchAndCapture().run();

        verify(imageEditClient, never()).edit(any(), anyString());
        verify(callService, never()).startCall(any(), anyString(), anyInt(), anyString(), any(), any(), any(), any());
        verify(resultService).transferAndWriteBack(task, List.of("https://reuse/edit.png"));
    }

    @Test
    public void testRun_imageEditDefiniteFailure_marksCallAndTaskFailed() {
        AiGenerationTaskDO task = buildTask();
        task.getParams().setFunction("description_edit");
        AiModelDO model = AiModelDO.builder().id(MODEL_ID).model("wanx2.1-imageedit").build();
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        when(aiModelService.getModel(MODEL_ID)).thenReturn(model);
        when(capabilityMatrix.resolveImageEdit("wanx2.1-imageedit"))
                .thenReturn(new ModelCapabilityMatrix().resolveImageEdit("wanx2.1-imageedit"));
        when(imageEditClient.requestSnapshot(any(), anyString())).thenReturn(Map.of());
        when(imageEditClient.edit(any(), anyString())).thenThrow(
                new cn.iocoder.flymo.framework.common.exception.ServiceException(500, "图片编辑阶段：提交 HTTP 400"));

        dispatchAndCapture().run();

        verify(callService).markFailed(eq(900L), isNull(), anyString());
        verify(resultService).markFailed(eq(TASK_ID), anyString());
        verify(callService, never()).markOutcomeUnknown(anyLong(), any(), anyString());
    }

    @Test
    public void testRun_imageEditUnknownFailure_marksOutcomeUnknown() {
        AiGenerationTaskDO task = buildTask();
        task.getParams().setFunction("description_edit");
        AiModelDO model = AiModelDO.builder().id(MODEL_ID).model("wanx2.1-imageedit").build();
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        when(aiModelService.getModel(MODEL_ID)).thenReturn(model);
        when(capabilityMatrix.resolveImageEdit("wanx2.1-imageedit"))
                .thenReturn(new ModelCapabilityMatrix().resolveImageEdit("wanx2.1-imageedit"));
        when(imageEditClient.requestSnapshot(any(), anyString())).thenReturn(Map.of());
        when(imageEditClient.edit(any(), anyString())).thenThrow(
                new cn.iocoder.flymo.framework.common.exception.ServiceException(500, "图片编辑阶段：提交 HTTP 502")
                        .asOutcomeUnknown());

        dispatchAndCapture().run();

        verify(callService).markOutcomeUnknown(eq(900L), isNull(), anyString());
        verify(resultService).markOutcomeUnknown(eq(TASK_ID), anyString());
        verify(callService, never()).markFailed(anyLong(), any(), anyString());
    }
}
