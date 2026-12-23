package cn.iocoder.flymo.module.flymoo.service.aigeneration.upscale;

import cn.iocoder.flymo.framework.common.exception.ServiceException;
import cn.iocoder.flymo.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.flymo.module.ai.dal.dataobject.model.AiApiKeyDO;
import cn.iocoder.flymo.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.flymo.module.ai.service.model.AiApiKeyService;
import cn.iocoder.flymo.module.ai.service.model.AiModelService;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationCallDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationTaskDO;
import cn.iocoder.flymo.module.flymoo.framework.config.FlymooProperties;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.AiGenerationCallService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;

import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_UPSCALE_FAILED;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * {@link BailianImageUpscaler} 的单元测试：全离线（mock DashScopeHttpClient + 时间 seam），
 * 覆盖 factor<=1 零远端、提交+轮询成功、5xx/网络重试、4xx 不重试、FAILED/CANCELED/UNKNOWN 不重试、
 * 轮询超时、整批失败不留半批、密钥脱敏不落日志。
 */
public class BailianImageUpscalerTest extends BaseMockitoUnitTest {

    private static final Long MODEL_ID = 99L;
    private static final Long KEY_ID = 1L;
    private static final String API_KEY = "sk-test-secret-123456";
    private static final String SRC = "https://dashscope-result.oss/a.png";
    private static final String SRC2 = "https://dashscope-result.oss/b.png";
    private static final String OUT = "https://dashscope-result.oss/a-4k.png";
    private static final String SUBMIT_URL =
            "https://dashscope.aliyuncs.com/api/v1/services/aigc/image2image/image-synthesis";

    private BailianImageUpscaler upscaler;
    private AiModelService aiModelService;
    private AiApiKeyService aiApiKeyService;
    private DashScopeHttpClient httpClient;
    private FlymooProperties properties;
    private AiGenerationCallService callService;

    @BeforeEach
    public void setUp() {
        upscaler = spy(new BailianImageUpscaler());
        aiModelService = mock(AiModelService.class);
        aiApiKeyService = mock(AiApiKeyService.class);
        httpClient = mock(DashScopeHttpClient.class);
        properties = new FlymooProperties();
        callService = mock(AiGenerationCallService.class);
        properties.getAi().getUpscale().setModelId(MODEL_ID);
        properties.getAi().getUpscale().setRetry(1);
        properties.getAi().getUpscale().setPollIntervalSeconds(0);
        properties.getAi().getUpscale().setTaskTimeoutSeconds(240);
        ReflectionTestUtils.setField(upscaler, "aiModelService", aiModelService);
        ReflectionTestUtils.setField(upscaler, "aiApiKeyService", aiApiKeyService);
        ReflectionTestUtils.setField(upscaler, "httpClient", httpClient);
        ReflectionTestUtils.setField(upscaler, "properties", properties);
        ReflectionTestUtils.setField(upscaler, "callService", callService);
        lenient().when(aiModelService.getModel(MODEL_ID)).thenReturn(AiModelDO.builder()
                .id(MODEL_ID).keyId(KEY_ID).model("wanx2.1-imageedit").build());
        lenient().when(aiApiKeyService.getApiKey(KEY_ID)).thenReturn(AiApiKeyDO.builder()
                .id(KEY_ID).apiKey(API_KEY).build());
        // 时间 seam：固定时钟 + no-op sleep，离线确定性
        lenient().doReturn(0L).when(upscaler).nowMillis();
        lenient().doNothing().when(upscaler).sleep(anyLong());
    }

    private DashScopeHttpClient.Response ok(String body) {
        return new DashScopeHttpClient.Response(200, body);
    }

    /**
     * 超分失败异常带自定义「超分阶段」message（非错误码默认 msg），故只校验错误码。
     */
    private void assertUpscaleFailed(org.junit.jupiter.api.function.Executable executable) {
        ServiceException ex = assertThrows(ServiceException.class, executable);
        assertEquals(AI_UPSCALE_FAILED.getCode(), ex.getCode());
    }

    private String submitOk(String taskId) {
        return "{\"output\":{\"task_id\":\"" + taskId + "\",\"task_status\":\"PENDING\"},\"request_id\":\"r\"}";
    }

    private String task(String status, String url) {
        return url == null
                ? "{\"output\":{\"task_status\":\"" + status + "\"}}"
                : "{\"output\":{\"task_status\":\"" + status + "\",\"results\":[{\"url\":\"" + url + "\"}]}}";
    }

    private void stubSubmitThenPoll(String taskId, String resultUrl) {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok(submitOk(taskId)));
        when(httpClient.execute(eq("GET"), anyString(), anyMap(), isNull()))
                .thenReturn(ok(task("SUCCEEDED", resultUrl)));
    }

    // ========== factor<=1 passthrough ==========

    @Test
    public void testUpscale_factor1_passthroughZeroHttp() {
        List<String> src = List.of(SRC);

        List<String> out = upscaler.upscale(src, 1);

        assertSame(src, out);
        verifyNoInteractions(httpClient);
    }

    @Test
    public void testUpscale_factor0AndNegative_passthroughZeroHttp() {
        List<String> src = List.of(SRC);

        assertSame(src, upscaler.upscale(src, 0));
        assertSame(src, upscaler.upscale(src, -1));
        verifyNoInteractions(httpClient);
    }

    // ========== submit + poll success ==========

    @Test
    public void testUpscale_factor3_submitPollSuccess_exactContract() {
        stubSubmitThenPoll("task-1", OUT);

        List<String> out = upscaler.upscale(List.of(SRC), 3);

        assertEquals(List.of(OUT), out);
        // 提交：URL / 头 / 体字段名严格按 §5.8.2
        ArgumentCaptor<String> urlCaptor = ArgumentCaptor.forClass(String.class);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, String>> headerCaptor = ArgumentCaptor.forClass((Class) Map.class);
        ArgumentCaptor<String> bodyCaptor = ArgumentCaptor.forClass(String.class);
        verify(httpClient).execute(eq("POST"), urlCaptor.capture(), headerCaptor.capture(), bodyCaptor.capture());
        assertEquals(SUBMIT_URL, urlCaptor.getValue());
        Map<String, String> headers = headerCaptor.getValue();
        assertEquals("Bearer " + API_KEY, headers.get("Authorization"));
        assertEquals("enable", headers.get("X-DashScope-Async"));
        String body = bodyCaptor.getValue();
        assertTrue(body.contains("\"model\":\"wanx2.1-imageedit\""), body);
        assertTrue(body.contains("\"function\":\"super_resolution\""), body);
        assertTrue(body.contains("\"prompt\":\"图像超分。\""), body);
        assertTrue(body.contains("\"base_image_url\":\"" + SRC + "\""), body);
        assertTrue(body.contains("\"upscale_factor\":3"), body);
        assertTrue(body.contains("\"n\":1"), body);
        // 轮询：GET /api/v1/tasks/{id}
        verify(httpClient).execute(eq("GET"),
                eq("https://dashscope.aliyuncs.com/api/v1/tasks/task-1"), anyMap(), isNull());
    }

    @Test
    public void testUpscale_multipleImages_allSucceedInOrder() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok(submitOk("t1")), ok(submitOk("t2")));
        when(httpClient.execute(eq("GET"), anyString(), anyMap(), isNull()))
                .thenReturn(ok(task("SUCCEEDED", OUT)), ok(task("SUCCEEDED", "https://oss/b-4k.png")));

        List<String> out = upscaler.upscale(List.of(SRC, SRC2), 3);

        assertEquals(List.of(OUT, "https://oss/b-4k.png"), out);
        verify(httpClient, times(2)).execute(eq("POST"), anyString(), anyMap(), anyString());
        verify(httpClient, times(2)).execute(eq("GET"), anyString(), anyMap(), isNull());
    }

    // ========== single paid POST: ambiguous outcome is OUTCOME_UNKNOWN ==========

    @Test
    public void testUpscale_5xx_singleAttemptOutcomeUnknown() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(new DashScopeHttpClient.Response(500, "err"), ok(submitOk("t")));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> upscaler.upscale(List.of(SRC), 3));

        assertEquals(AI_UPSCALE_FAILED.getCode(), ex.getCode());
        assertTrue(ex.isOutcomeUnknown());
        // 付费 POST 不自动重试，避免重复计费
        verify(httpClient, times(1)).execute(eq("POST"), anyString(), anyMap(), anyString());
    }

    @Test
    public void testUpscale_networkError_singleAttemptOutcomeUnknown() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenThrow(new RuntimeException("connection reset"))
                .thenReturn(ok(submitOk("t")));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> upscaler.upscale(List.of(SRC), 3));

        assertEquals(AI_UPSCALE_FAILED.getCode(), ex.getCode());
        assertTrue(ex.isOutcomeUnknown());
        verify(httpClient, times(1)).execute(eq("POST"), anyString(), anyMap(), anyString());
    }

    @Test
    public void testUpscale_submitWithoutTaskId_outcomeUnknown() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok("{\"output\":{\"task_status\":\"PENDING\"}}"));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> upscaler.upscale(List.of(SRC), 3));

        assertEquals(AI_UPSCALE_FAILED.getCode(), ex.getCode());
        assertTrue(ex.isOutcomeUnknown());
        verify(httpClient, times(1)).execute(eq("POST"), anyString(), anyMap(), anyString());
    }

    @Test
    public void testUpscale_4xxNoRetry_definiteFailed() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(new DashScopeHttpClient.Response(400, "bad request"));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> upscaler.upscale(List.of(SRC), 3));

        assertEquals(AI_UPSCALE_FAILED.getCode(), ex.getCode());
        assertFalse(ex.isOutcomeUnknown());
        verify(httpClient, times(1)).execute(eq("POST"), anyString(), anyMap(), anyString());
        verify(httpClient, never()).execute(eq("GET"), anyString(), anyMap(), isNull());
    }

    @Test
    public void testUpscale_poll5xx_retriedThenSuccess() {
        properties.getAi().getUpscale().setRetry(1);
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok(submitOk("t")));
        when(httpClient.execute(eq("GET"), anyString(), anyMap(), isNull()))
                .thenReturn(new DashScopeHttpClient.Response(500, "err"), ok(task("SUCCEEDED", OUT)));

        assertEquals(List.of(OUT), upscaler.upscale(List.of(SRC), 3));

        verify(httpClient, times(2)).execute(eq("GET"), anyString(), anyMap(), isNull());
    }

    // ========== terminal task status: no retry ==========

    @Test
    public void testUpscale_taskFailedNoRetry() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok(submitOk("t")));
        when(httpClient.execute(eq("GET"), anyString(), anyMap(), isNull()))
                .thenReturn(ok(task("FAILED", null)));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> upscaler.upscale(List.of(SRC), 3));

        assertEquals(AI_UPSCALE_FAILED.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("超分阶段"), ex.getMessage());
        assertTrue(ex.getMessage().contains("FAILED"), ex.getMessage());
        assertFalse(ex.isOutcomeUnknown());
        verify(httpClient, times(1)).execute(eq("GET"), anyString(), anyMap(), isNull());
    }

    @Test
    public void testUpscale_taskCanceledNoRetry() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok(submitOk("t")));
        when(httpClient.execute(eq("GET"), anyString(), anyMap(), isNull()))
                .thenReturn(ok(task("CANCELED", null)));

        assertUpscaleFailed(() -> upscaler.upscale(List.of(SRC), 3));
        verify(httpClient, times(1)).execute(eq("GET"), anyString(), anyMap(), isNull());
    }

    @Test
    public void testUpscale_taskUnknownNoRetry() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok(submitOk("t")));
        when(httpClient.execute(eq("GET"), anyString(), anyMap(), isNull()))
                .thenReturn(ok(task("UNKNOWN", null)));

        assertUpscaleFailed(() -> upscaler.upscale(List.of(SRC), 3));
        verify(httpClient, times(1)).execute(eq("GET"), anyString(), anyMap(), isNull());
    }

    // ========== poll timeout ==========

    @Test
    public void testUpscale_pollTimeout() {
        properties.getAi().getUpscale().setTaskTimeoutSeconds(1);
        properties.getAi().getUpscale().setPollIntervalSeconds(1);
        // deadline = 0 + 1000；轮询后时钟跳到 2000 >= 1000 → 超时
        doReturn(0L, 2000L).when(upscaler).nowMillis();
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok(submitOk("t")));
        when(httpClient.execute(eq("GET"), anyString(), anyMap(), isNull()))
                .thenReturn(ok(task("PENDING", null)));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> upscaler.upscale(List.of(SRC), 3));

        assertEquals(AI_UPSCALE_FAILED.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("超时"), ex.getMessage());
        assertTrue(ex.isOutcomeUnknown());
    }

    @Test
    public void testUpscale_pollPendingThenSucceeded() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok(submitOk("t")));
        when(httpClient.execute(eq("GET"), anyString(), anyMap(), isNull()))
                .thenReturn(ok(task("RUNNING", null)), ok(task("SUCCEEDED", OUT)));

        assertEquals(List.of(OUT), upscaler.upscale(List.of(SRC), 3));

        verify(httpClient, times(2)).execute(eq("GET"), anyString(), anyMap(), isNull());
        verify(upscaler, times(1)).sleep(anyLong());
    }

    // ========== partial batch failure ==========

    @Test
    public void testUpscale_partialBatchFailure_throwsNoHalfBatch() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok(submitOk("t1")), new DashScopeHttpClient.Response(400, "bad"));
        when(httpClient.execute(eq("GET"), anyString(), anyMap(), isNull()))
                .thenReturn(ok(task("SUCCEEDED", OUT)));

        // 第一张成功、第二张提交失败 → 整批抛出，不返回半批
        assertUpscaleFailed(() -> upscaler.upscale(List.of(SRC, SRC2), 3));

        verify(httpClient, times(2)).execute(eq("POST"), anyString(), anyMap(), anyString());
        verify(httpClient, times(1)).execute(eq("GET"), anyString(), anyMap(), isNull());
    }

    // ========== key never logged ==========

    @Test
    public void testUpscale_networkError_sanitizesKey() {
        properties.getAi().getUpscale().setRetry(0);
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenThrow(new RuntimeException(
                        "connection failed Authorization: Bearer sk-abcdef1234567890 apiKey=SECRET_VALUE_123"));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> upscaler.upscale(List.of(SRC), 3));

        assertEquals(AI_UPSCALE_FAILED.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("超分阶段"), ex.getMessage());
        assertFalse(ex.getMessage().contains("sk-abcdef1234567890"), ex.getMessage());
        assertFalse(ex.getMessage().contains("SECRET_VALUE_123"), ex.getMessage());
    }

    // ========== task context ledger: per-image reuse and transitions ==========

    @Test
    public void testUpscale_taskContext_reusesSucceededImage_skipsHttp() {
        AiGenerationTaskDO task = AiGenerationTaskDO.builder().id(700L).retryCount(0).build();
        when(callService.findReusableUpscaleUrl(700L, SRC)).thenReturn(OUT);
        when(callService.findReusableUpscaleUrl(700L, SRC2)).thenReturn(null);
        when(callService.startCall(eq(task), eq(AiGenerationCallDO.TYPE_UPSCALE), eq(1), anyString(),
                eq("TongYi"), eq("wanx2.1-imageedit"), eq(SRC2), any()))
                .thenReturn(AiGenerationCallDO.builder().id(902L).status(AiGenerationCallDO.STATUS_STARTED).build());
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok(submitOk("t2")));
        when(httpClient.execute(eq("GET"), anyString(), anyMap(), isNull()))
                .thenReturn(ok(task("SUCCEEDED", "https://oss/b-4k.png")));

        List<String> out = upscaler.upscale(task, List.of(SRC, SRC2), 3);

        assertEquals(List.of(OUT, "https://oss/b-4k.png"), out);
        // 只对未成功的第二张发起 POST
        verify(httpClient, times(1)).execute(eq("POST"), anyString(), anyMap(), anyString());
        verify(callService).markSucceeded(eq(902L), eq("t2"), any(), any(), eq(List.of("https://oss/b-4k.png")));
    }

    @Test
    public void testUpscale_taskContext_5xx_marksLedgerOutcomeUnknown() {
        AiGenerationTaskDO task = AiGenerationTaskDO.builder().id(701L).retryCount(1).build();
        when(callService.startCall(eq(task), eq(AiGenerationCallDO.TYPE_UPSCALE), eq(0), anyString(),
                eq("TongYi"), eq("wanx2.1-imageedit"), eq(SRC), any()))
                .thenReturn(AiGenerationCallDO.builder().id(903L).status(AiGenerationCallDO.STATUS_STARTED).build());
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(new DashScopeHttpClient.Response(503, "down"));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> upscaler.upscale(task, List.of(SRC), 3));

        assertTrue(ex.isOutcomeUnknown());
        verify(callService).markOutcomeUnknown(eq(903L), isNull(), anyString());
        verify(callService, never()).markFailed(anyLong(), any(), anyString());
    }

    @Test
    public void testUpscale_taskContext_4xx_marksLedgerFailed() {
        AiGenerationTaskDO task = AiGenerationTaskDO.builder().id(702L).retryCount(0).build();
        when(callService.startCall(eq(task), eq(AiGenerationCallDO.TYPE_UPSCALE), eq(0), anyString(),
                eq("TongYi"), eq("wanx2.1-imageedit"), eq(SRC), any()))
                .thenReturn(AiGenerationCallDO.builder().id(904L).status(AiGenerationCallDO.STATUS_STARTED).build());
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(new DashScopeHttpClient.Response(400, "bad"));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> upscaler.upscale(task, List.of(SRC), 3));

        assertFalse(ex.isOutcomeUnknown());
        verify(callService).markFailed(eq(904L), isNull(), anyString());
    }

    @Test
    public void testUpscale_modelUnconfigured_throws() {
        properties.getAi().getUpscale().setModelId(null);

        assertUpscaleFailed(() -> upscaler.upscale(List.of(SRC), 3));
        verifyNoInteractions(httpClient);
    }

}