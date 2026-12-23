package cn.iocoder.flymo.module.flymoo.service.aigeneration;

import cn.iocoder.flymo.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.flymo.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.flymo.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.flymo.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.flymo.module.ai.service.model.AiModelService;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenParamsDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationCallDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationPlanDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationTaskDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationPlanMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationTaskMapper;
import cn.iocoder.flymo.module.flymoo.enums.AiGenTypeEnum;
import cn.iocoder.flymo.module.flymoo.enums.AiGenerationStatusEnum;
import cn.iocoder.flymo.module.flymoo.framework.config.FlymooProperties;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.adapter.GenerationContext;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.adapter.VideoGenerationAdapter;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.adapter.VideoGenerationAdapterRouter;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.adapter.VideoGenerationContextBuilder;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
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
 * {@link AiVideoGenerationExecutor} 的单元测试：CAS 抢占唯一执行者、线程池拒绝回退、
 * submit→updateSubmitted（保持 RUNNING）、immediatelyDone 直接转存、失败置 FAILED、租户上下文、退避（详设 §5.8 / §7.3）
 */
public class AiVideoGenerationExecutorTest extends BaseMockitoUnitTest {

    private static final Long TASK_ID = 500L;
    private static final Long MODEL_ID = 66L;
    private static final String DOU_BAO = AiPlatformEnum.DOU_BAO.getPlatform();
    private static final Integer PENDING = AiGenerationStatusEnum.PENDING.getStatus();
    private static final Integer RUNNING = AiGenerationStatusEnum.RUNNING.getStatus();

    @InjectMocks
    private AiVideoGenerationExecutor executor;

    @Mock
    private AiModelService aiModelService;
    @Mock
    private VideoGenerationAdapterRouter adapterRouter;
    @Mock
    private VideoGenerationContextBuilder contextBuilder;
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
    private VideoGenerationAdapter adapter;

    @Spy
    private FlymooProperties properties = new FlymooProperties();

    @org.junit.jupiter.api.BeforeEach
    public void stubCallService() {
        lenient().when(callService.startCall(any(), anyString(), anyInt(), anyString(),
                        anyString(), anyString(), anyString(), any()))
                .thenReturn(AiGenerationCallDO.builder().id(901L).status(AiGenerationCallDO.STATUS_STARTED).build());
    }

    private AiGenerationTaskDO buildTask() {
        AiGenParamsDTO params = new AiGenParamsDTO();
        params.setDurationSeconds(5);
        params.setRatio("16:9");
        params.setCount(1);
        AiGenerationTaskDO task = AiGenerationTaskDO.builder()
                .id(TASK_ID).processId(100L).nodeCode("VIDEO_PRODUCTION").styleId(7L)
                .genType(AiGenTypeEnum.VIDEO.getType()).modelId(MODEL_ID)
                .params(params).promptId(0L).promptSnapshot("a dress rotating")
                .requestId("req-1").externalTaskId("").status(RUNNING).retryCount(0).build();
        task.setTenantId(9L);
        task.setCreateTime(LocalDateTime.now());
        return task;
    }

    private GenerationContext mockAdapterChain() {
        when(aiModelService.getModel(MODEL_ID)).thenReturn(AiModelDO.builder()
                .id(MODEL_ID).model("seedance-1-0").platform(DOU_BAO).build());
        when(adapterRouter.get(DOU_BAO)).thenReturn(adapter);
        GenerationContext ctx = GenerationContext.builder().modelId(MODEL_ID).model("seedance-1-0").build();
        when(contextBuilder.build(any(AiGenerationTaskDO.class))).thenReturn(ctx);
        return ctx;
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
    public void testRun_submitSuccess_persistsExternalIdAndNextPoll_staysRunning() {
        AiGenerationTaskDO task = buildTask();
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        mockAdapterChain();
        when(adapter.submit(any())).thenReturn(new VideoGenerationAdapter.SubmitResult("ext-1", false, List.of()));

        dispatchAndCapture().run();

        ArgumentCaptor<LocalDateTime> next = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(taskMapper).updateSubmitted(eq(TASK_ID), eq("ext-1"), next.capture());
        // createTime≈now → elapsed≈0 → 起始间隔 30s
        assertTrue(next.getValue().isAfter(LocalDateTime.now().plusSeconds(20)));
        assertTrue(next.getValue().isBefore(LocalDateTime.now().plusSeconds(40)));
        // 异步提交不直接转存，交轮询
        verifyNoInteractions(resultService);
    }

    @Test
    public void testRun_immediatelyDone_transfersDirectly_noUpdateSubmitted() {
        AiGenerationTaskDO task = buildTask();
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        mockAdapterChain();
        when(adapter.submit(any())).thenReturn(new VideoGenerationAdapter.SubmitResult(
                "ext-1", true, List.of("https://v.mp4")));

        dispatchAndCapture().run();

        verify(resultService).transferAndWriteBack(task, List.of("https://v.mp4"));
        verify(taskMapper, never()).updateSubmitted(anyLong(), anyString(), any());
        verify(resultService, never()).markFailed(anyLong(), anyString());
    }

    @Test
    public void testRun_submitThrows_marksFailedWithRawMessage() {
        AiGenerationTaskDO task = buildTask();
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        mockAdapterChain();
        when(adapter.submit(any())).thenThrow(new IllegalStateException("ark 500"));

        dispatchAndCapture().run();

        // markFailed 入参为原始 message，脱敏在 ResultService 内统一处理
        verify(resultService).markFailed(TASK_ID, "ark 500");
        verify(taskMapper, never()).updateSubmitted(anyLong(), anyString(), any());
        verify(resultService, never()).transferAndWriteBack(any(), anyList());
    }

    @Test
    public void testRun_restoresTenantContextForAsyncThread() {
        AiGenerationTaskDO task = buildTask();
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        mockAdapterChain();
        AtomicReference<Long> tenantDuringSubmit = new AtomicReference<>();
        when(adapter.submit(any())).thenAnswer(invocation -> {
            tenantDuringSubmit.set(TenantContextHolder.getTenantId());
            return new VideoGenerationAdapter.SubmitResult("ext-1", false, List.of());
        });
        TenantContextHolder.setTenantId(null);

        dispatchAndCapture().run();

        assertEquals(9L, tenantDuringSubmit.get());
        assertNull(TenantContextHolder.getTenantId());
    }

    @Test
    public void testRun_taskMissing_noop() {
        when(taskMapper.selectById(TASK_ID)).thenReturn(null);

        dispatchAndCapture().run();

        verifyNoInteractions(resultService);
        verifyNoInteractions(aiModelService);
        verifyNoInteractions(adapter);
    }

    @Test
    public void testRun_contextBuilderThrows_marksFailed() {
        AiGenerationTaskDO task = buildTask();
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        when(aiModelService.getModel(MODEL_ID)).thenReturn(AiModelDO.builder()
                .id(MODEL_ID).model("seedance-1-0").platform(DOU_BAO).build());
        when(adapterRouter.get(DOU_BAO)).thenReturn(adapter);
        when(contextBuilder.build(any())).thenThrow(new IllegalStateException("视频模型密钥未配置"));

        dispatchAndCapture().run();

        verify(resultService).markFailed(TASK_ID, "视频模型密钥未配置");
        verifyNoInteractions(adapter);
    }

    @Test
    public void testRun_routerThrows_marksFailed() {
        AiGenerationTaskDO task = buildTask();
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        when(aiModelService.getModel(MODEL_ID)).thenReturn(AiModelDO.builder()
                .id(MODEL_ID).model("seedance-1-0").platform("Gemini").build());
        when(adapterRouter.get("Gemini")).thenThrow(new IllegalStateException("无平台对应的视频适配器"));

        dispatchAndCapture().run();

        verify(resultService).markFailed(TASK_ID, "无平台对应的视频适配器");
    }

    // ========== P0 计划审批门禁 / 调用账本 / 结果未知 ==========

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
    public void testRun_unapprovedPlanRejectedBeforeSubmit() {
        AiGenerationTaskDO task = buildTask();
        task.setPlanId(900L);
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        // dispatch 时已审批放行，run 兜底校验时计划未审批
        when(planMapper.selectById(900L)).thenReturn(
                AiGenerationPlanDO.builder().id(900L).status(AiGenerationPlanDO.STATUS_APPROVED).build(),
                AiGenerationPlanDO.builder().id(900L).status(AiGenerationPlanDO.STATUS_PENDING_APPROVAL).build());

        dispatchAndCapture().run();

        verify(resultService).markFailed(TASK_ID, "生成计划未审批");
        verifyNoInteractions(adapter);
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
    public void testRun_submitSuccess_ledgerSucceededWithExternalId() {
        AiGenerationTaskDO task = buildTask();
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        mockAdapterChain();
        when(adapter.submit(any())).thenReturn(new VideoGenerationAdapter.SubmitResult("ext-1", false, List.of()));

        dispatchAndCapture().run();

        org.mockito.InOrder inOrder = inOrder(callService, adapter);
        ArgumentCaptor<Object> snapshot = ArgumentCaptor.forClass(Object.class);
        inOrder.verify(callService).startCall(eq(task), eq(AiGenerationCallDO.TYPE_VIDEO_SUBMIT), eq(0),
                eq("task:" + TASK_ID + ":video:1:0"), eq(DOU_BAO), eq("seedance-1-0"), eq(""),
                snapshot.capture());
        inOrder.verify(adapter).submit(any());
        inOrder.verify(callService).markSucceeded(eq(901L), eq("ext-1"), any(), any(), eq(List.of()));
        verify(callService, never()).markFailed(anyLong(), any(), anyString());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void testRun_requestSnapshotContainsOrderedRefUrlsAndRoles() {
        AiGenerationTaskDO task = buildTask();
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        GenerationContext ctx = mockAdapterChain();
        ctx.setRefMedias(List.of(
                new GenerationContext.RefMedia("https://oss/first.png", "first_frame"),
                new GenerationContext.RefMedia("https://oss/last.png", "last_frame"),
                new GenerationContext.RefMedia("https://oss/extra.png", "reference_image")));
        when(adapter.submit(any())).thenReturn(new VideoGenerationAdapter.SubmitResult("ext-1", false, List.of()));

        dispatchAndCapture().run();

        ArgumentCaptor<Object> snapshot = ArgumentCaptor.forClass(Object.class);
        verify(callService).startCall(eq(task), eq(AiGenerationCallDO.TYPE_VIDEO_SUBMIT), eq(0),
                eq("task:" + TASK_ID + ":video:1:0"), eq(DOU_BAO), eq("seedance-1-0"), eq(""),
                snapshot.capture());
        Map<String, Object> map = (Map<String, Object>) snapshot.getValue();
        List<Map<String, Object>> refs = (List<Map<String, Object>>) map.get("refImages");
        assertNotNull(refs);
        assertEquals(3, refs.size());
        assertEquals(0, refs.get(0).get("order"));
        assertEquals("first_frame", refs.get(0).get("role"));
        assertEquals("https://oss/first.png", refs.get(0).get("url"));
        assertEquals(1, refs.get(1).get("order"));
        assertEquals("last_frame", refs.get(1).get("role"));
        assertEquals("https://oss/last.png", refs.get(1).get("url"));
        assertEquals(2, refs.get(2).get("order"));
        assertEquals("reference_image", refs.get(2).get("role"));
        assertEquals("https://oss/extra.png", refs.get(2).get("url"));
    }

    @Test
    @SuppressWarnings("unchecked")
    public void testRun_requestSnapshotRecordsNegativePromptSeedAndWanI2VParams() {
        AiGenerationTaskDO task = buildTask();
        task.getParams().setNegativePrompt("blurry");
        task.getParams().setSeed(77);
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        GenerationContext ctx = mockAdapterChain();
        ctx.setModel("wan2.7-i2v-2026-04-25");
        ctx.setParams(task.getParams());
        when(adapter.submit(any())).thenReturn(new VideoGenerationAdapter.SubmitResult("ext-1", false, List.of()));

        dispatchAndCapture().run();

        ArgumentCaptor<Object> snapshot = ArgumentCaptor.forClass(Object.class);
        verify(callService).startCall(eq(task), eq(AiGenerationCallDO.TYPE_VIDEO_SUBMIT), eq(0),
                eq("task:" + TASK_ID + ":video:1:0"), eq(DOU_BAO), eq("seedance-1-0"), eq(""),
                snapshot.capture());
        Map<String, Object> map = (Map<String, Object>) snapshot.getValue();
        Map<String, Object> params = (Map<String, Object>) map.get("params");
        assertFalse(params.containsKey("ratio"));
        assertFalse(params.containsKey("audioEnabled"));
        assertEquals("blurry", params.get("negativePrompt"));
        assertEquals(77, params.get("seed"));
    }

    @Test
    public void testRun_submitThrowsOutcomeUnknown_marksCallAndTaskUnknown() {
        AiGenerationTaskDO task = buildTask();
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        mockAdapterChain();
        when(adapter.submit(any())).thenThrow(
                new cn.iocoder.flymo.framework.common.exception.ServiceException(500, "ark 503 unknown")
                        .asOutcomeUnknown());

        dispatchAndCapture().run();

        verify(callService).markOutcomeUnknown(901L, null, "ark 503 unknown");
        verify(resultService).markOutcomeUnknown(TASK_ID, "ark 503 unknown");
        verify(callService, never()).markFailed(anyLong(), any(), anyString());
        verify(resultService, never()).markFailed(anyLong(), anyString());
        verify(taskMapper, never()).updateSubmitted(anyLong(), anyString(), any());
    }

    @Test
    public void testRun_submitBlankExternalId_marksOutcomeUnknownAndNoPolling() {
        AiGenerationTaskDO task = buildTask();
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        mockAdapterChain();
        when(adapter.submit(any())).thenReturn(new VideoGenerationAdapter.SubmitResult("  ", false, List.of()));

        dispatchAndCapture().run();

        verify(callService).markOutcomeUnknown(eq(901L), isNull(), eq("视频提交未返回外部任务 id"));
        verify(resultService).markOutcomeUnknown(TASK_ID, "视频提交未返回外部任务 id");
        verify(taskMapper, never()).updateSubmitted(anyLong(), anyString(), any());
        verify(callService, never()).markSucceeded(anyLong(), any(), any(), any(), anyList());
    }

    @Test
    public void testRun_submitThrowsDefinite_marksCallFailed() {
        AiGenerationTaskDO task = buildTask();
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        mockAdapterChain();
        when(adapter.submit(any())).thenThrow(new IllegalStateException("ark 400"));

        dispatchAndCapture().run();

        verify(callService).markFailed(901L, null, "ark 400");
        verify(callService, never()).markOutcomeUnknown(anyLong(), any(), anyString());
    }

    @Test
    public void testRun_backoff_elapsed120_nextPollPlus300() {
        AiGenerationTaskDO task = buildTask();
        task.setCreateTime(LocalDateTime.now().minusSeconds(120));
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        mockAdapterChain();
        when(adapter.submit(any())).thenReturn(new VideoGenerationAdapter.SubmitResult("ext-1", false, List.of()));

        dispatchAndCapture().run();

        ArgumentCaptor<LocalDateTime> next = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(taskMapper).updateSubmitted(eq(TASK_ID), eq("ext-1"), next.capture());
        // elapsed=120s → 30*2^4=480 钳制 300s
        assertTrue(next.getValue().isAfter(LocalDateTime.now().plusSeconds(290)));
        assertTrue(next.getValue().isBefore(LocalDateTime.now().plusSeconds(310)));
    }

}