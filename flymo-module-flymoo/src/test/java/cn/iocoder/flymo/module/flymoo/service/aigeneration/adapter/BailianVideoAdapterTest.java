package cn.iocoder.flymo.module.flymoo.service.aigeneration.adapter;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import cn.iocoder.flymo.framework.common.exception.ServiceException;
import cn.iocoder.flymo.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.flymo.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenParamsDTO;
import cn.iocoder.flymo.module.flymoo.framework.config.FlymooProperties;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;

import java.util.List;
import java.util.Map;

import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_SUBMIT_FAILED;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * {@link BailianVideoAdapter} 的单元测试（mock {@link VideoHttpClient} seam，离线）：
 * 提交/查询字段映射（官方文档 2026-11-23 核实）、首尾帧、5xx/网络重试、4xx 不重试、状态映射、
 * 密钥脱敏（详设 §5.8.1 / §7.3 / §8.3）
 */
public class BailianVideoAdapterTest extends BaseMockitoUnitTest {

    private static final String SUBMIT_URL =
            "https://dashscope.aliyuncs.com/api/v1/services/aigc/video-generation/video-synthesis";
    private static final String TASKS_URL = "https://dashscope.aliyuncs.com/api/v1/tasks/";

    @InjectMocks
    private BailianVideoAdapter adapter;

    @Mock
    private VideoHttpClient httpClient;

    @Spy
    private FlymooProperties properties = new FlymooProperties();

    private GenerationContext ctx(List<String> refs) {
        return ctx(refs, null);
    }

    private GenerationContext ctx(List<String> refs, String baseUrl) {
        return ctx(refs, baseUrl, "wan2.7-i2v-2026-04-25");
    }

    private GenerationContext ctx(List<String> refs, String baseUrl, String model) {
        AiGenParamsDTO params = new AiGenParamsDTO();
        params.setDurationSeconds(5);
        params.setRatio("16:9");
        params.setAudioEnabled(true);
        java.util.List<GenerationContext.RefMedia> medias = new java.util.ArrayList<>();
        for (int i = 0; i < refs.size(); i++) {
            String role = i == 0 ? "first_frame" : (i == 1 ? "last_frame" : "reference_image");
            medias.add(new GenerationContext.RefMedia(refs.get(i), role));
        }
        return GenerationContext.builder()
                .modelId(88L).model(model).apiKey("sk-test-key")
                .baseUrl(baseUrl)
                .params(params).refMedias(medias).promptSnapshot("a dress rotating")
                .build();
    }

    private VideoHttpClient.Response ok(String body) {
        return new VideoHttpClient.Response(200, body);
    }

    private String submitOkBody() {
        return "{\"output\":{\"task_id\":\"task-123\",\"task_status\":\"PENDING\"},"
                + "\"request_id\":\"req-1\"}";
    }

    // ========== platform ==========

    @Test
    public void testPlatform_isTongYi() {
        assertEquals(AiPlatformEnum.TONG_YI.getPlatform(), adapter.platform());
    }

    // ========== submit ==========

    @Test
    public void testSubmit_success_returnsTaskIdNotImmediatelyDone() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok(submitOkBody()));

        VideoGenerationAdapter.SubmitResult result = adapter.submit(ctx(List.of()));

        assertEquals("task-123", result.externalTaskId());
        assertFalse(result.immediatelyDone());
        assertTrue(result.resultUrls().isEmpty());
    }

    @Test
    public void testSubmit_headers_includeAsyncEnableAndBearer() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok(submitOkBody()));
        ArgumentCaptor<String> url = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Map<String, String>> headers = ArgumentCaptor.forClass(Map.class);

        adapter.submit(ctx(List.of()));

        verify(httpClient).execute(eq("POST"), url.capture(), headers.capture(), anyString());
        assertEquals(SUBMIT_URL, url.getValue());
        assertEquals("enable", headers.getValue().get("X-DashScope-Async"));
        assertEquals("application/json", headers.getValue().get("Content-Type"));
        assertTrue(headers.getValue().get("Authorization").startsWith("Bearer "));
    }

    @Test
    public void testSubmit_bodyContainsVerifiedFields() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok(submitOkBody()));
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);

        adapter.submit(ctx(List.of()));

        verify(httpClient).execute(eq("POST"), anyString(), anyMap(), body.capture());
        JSONObject json = JSONUtil.parseObj(body.getValue());
        assertEquals("wan2.7-i2v-2026-04-25", json.getStr("model"));
        assertEquals("a dress rotating", json.getJSONObject("input").getStr("prompt"));
        JSONObject parameters = json.getJSONObject("parameters");
        assertEquals(5, parameters.getInt("duration"));
        // 未核实的字段不发送；wan2.7-i2v 无 ratio
        assertFalse(parameters.containsKey("watermark"));
        assertFalse(parameters.containsKey("seed"));
        assertFalse(parameters.containsKey("resolution"));
        assertFalse(parameters.containsKey("ratio"));
    }

    @Test
    public void testSubmit_noRefs_noMediaArray() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok(submitOkBody()));
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);

        adapter.submit(ctx(List.of()));

        verify(httpClient).execute(eq("POST"), anyString(), anyMap(), body.capture());
        JSONObject input = JSONUtil.parseObj(body.getValue()).getJSONObject("input");
        assertFalse(input.containsKey("media"));
    }

    @Test
    public void testSubmit_firstAndLastFrameMedia() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok(submitOkBody()));
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);

        adapter.submit(ctx(List.of("https://img/first.png", "https://img/last.png")));

        verify(httpClient).execute(eq("POST"), anyString(), anyMap(), body.capture());
        JSONArray media = JSONUtil.parseObj(body.getValue()).getJSONObject("input").getJSONArray("media");
        assertEquals(2, media.size());
        assertEquals("first_frame", media.getJSONObject(0).getStr("type"));
        assertEquals("https://img/first.png", media.getJSONObject(0).getStr("url"));
        assertEquals("last_frame", media.getJSONObject(1).getStr("type"));
        assertEquals("https://img/last.png", media.getJSONObject(1).getStr("url"));
    }

    @Test
    public void testSubmit_withRefs_ratioNotSent() {
        // 官方图生视频参数表无 ratio（输出比例由首帧决定），仅文生视频发送
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok(submitOkBody()));
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);

        adapter.submit(ctx(List.of("https://img/first.png")));

        verify(httpClient).execute(eq("POST"), anyString(), anyMap(), body.capture());
        JSONObject parameters = JSONUtil.parseObj(body.getValue()).getJSONObject("parameters");
        assertFalse(parameters.containsKey("ratio"));
        assertEquals(5, parameters.getInt("duration"));
    }

    @Test
    public void testSubmit_singleRef_onlyFirstFrame() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok(submitOkBody()));
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);

        adapter.submit(ctx(List.of("https://img/only.png")));

        verify(httpClient).execute(eq("POST"), anyString(), anyMap(), body.capture());
        JSONArray media = JSONUtil.parseObj(body.getValue()).getJSONObject("input").getJSONArray("media");
        assertEquals(1, media.size());
        assertEquals("first_frame", media.getJSONObject(0).getStr("type"));
    }

    @Test
    public void testSubmit_audioEnabled_notMappedToAnyField() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok(submitOkBody()));
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);

        adapter.submit(ctx(List.of()));

        verify(httpClient).execute(eq("POST"), anyString(), anyMap(), body.capture());
        JSONObject json = JSONUtil.parseObj(body.getValue());
        assertFalse(json.getJSONObject("parameters").containsKey("generate_audio"));
        assertFalse(json.getJSONObject("input").containsKey("audio_url"));
    }

    @Test
    public void testSubmit_noTaskId_throwsOutcomeUnknown() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok("{\"output\":{\"task_status\":\"PENDING\"}}"));

        ServiceException ex = assertThrows(ServiceException.class, () -> adapter.submit(ctx(List.of())));
        assertEquals(AI_SUBMIT_FAILED.getCode(), ex.getCode());
        assertTrue(ex.isOutcomeUnknown());
    }

    @Test
    public void testSubmit_4xx_noRetry_definiteFailed() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(new VideoHttpClient.Response(400, "{\"code\":\"InvalidParameter\"}"));

        ServiceException ex = assertThrows(ServiceException.class, () -> adapter.submit(ctx(List.of())));
        assertEquals(AI_SUBMIT_FAILED.getCode(), ex.getCode());
        assertFalse(ex.isOutcomeUnknown());

        verify(httpClient, times(1)).execute(eq("POST"), anyString(), anyMap(), anyString());
    }

    @Test
    public void testSubmit_5xx_singleAttemptOutcomeUnknown() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(new VideoHttpClient.Response(500, "err"), ok(submitOkBody()));

        ServiceException ex = assertThrows(ServiceException.class, () -> adapter.submit(ctx(List.of())));
        assertEquals(AI_SUBMIT_FAILED.getCode(), ex.getCode());
        assertTrue(ex.isOutcomeUnknown());
        verify(httpClient, times(1)).execute(eq("POST"), anyString(), anyMap(), anyString());
    }

    @Test
    public void testSubmit_networkException_singleAttemptOutcomeUnknown() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenThrow(new RuntimeException("connection reset"));

        ServiceException ex = assertThrows(ServiceException.class, () -> adapter.submit(ctx(List.of())));
        assertEquals(AI_SUBMIT_FAILED.getCode(), ex.getCode());
        assertTrue(ex.isOutcomeUnknown());

        verify(httpClient, times(1)).execute(eq("POST"), anyString(), anyMap(), anyString());
    }

    @Test
    public void testSubmit_errorSanitized_noKeyLeak() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenThrow(new RuntimeException("Authorization: Bearer sk-abcdef1234567890"));

        ServiceException ex = assertThrows(ServiceException.class, () -> adapter.submit(ctx(List.of())));

        assertEquals(AI_SUBMIT_FAILED.getCode(), ex.getCode());
        assertFalse(ex.getMessage().contains("sk-abcdef1234567890"), ex.getMessage());
    }

    @Test
    public void testSubmit_blankBaseUrl_usesDefault() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok(submitOkBody()));
        ArgumentCaptor<String> url = ArgumentCaptor.forClass(String.class);

        adapter.submit(ctx(List.of(), null));

        verify(httpClient).execute(eq("POST"), url.capture(), anyMap(), anyString());
        assertEquals(SUBMIT_URL, url.getValue());
    }

    @Test
    public void testSubmit_customBaseUrl_trailingSlashTrimmed() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok(submitOkBody()));
        ArgumentCaptor<String> url = ArgumentCaptor.forClass(String.class);

        adapter.submit(ctx(List.of(), "https://ws123.cn-beijing.maas.aliyuncs.com/api/v1/"));

        verify(httpClient).execute(eq("POST"), url.capture(), anyMap(), anyString());
        assertEquals("https://ws123.cn-beijing.maas.aliyuncs.com/api/v1"
                + "/services/aigc/video-generation/video-synthesis", url.getValue());
    }

    // ========== query ==========

    @Test
    public void testQuery_succeeded_returnsVideoUrl() {
        when(httpClient.execute(eq("GET"), anyString(), anyMap(), isNull()))
                .thenReturn(ok("{\"output\":{\"task_id\":\"task-1\",\"task_status\":\"SUCCEEDED\","
                        + "\"video_url\":\"https://v.mp4\"}}"));
        ArgumentCaptor<String> url = ArgumentCaptor.forClass(String.class);

        VideoGenerationAdapter.QueryResult result = adapter.query("task-1", ctx(List.of()));

        assertEquals(VideoGenerationAdapter.Status.SUCCEEDED, result.status());
        assertEquals(List.of("https://v.mp4"), result.resultUrls());
        assertNull(result.errorMsg());
        verify(httpClient).execute(eq("GET"), url.capture(), anyMap(), isNull());
        assertEquals(TASKS_URL + "task-1", url.getValue());
    }

    @Test
    public void testQuery_pendingAndRunning_mapToRunning() {
        when(httpClient.execute(eq("GET"), anyString(), anyMap(), isNull()))
                .thenReturn(ok("{\"output\":{\"task_status\":\"PENDING\"}}"),
                        ok("{\"output\":{\"task_status\":\"RUNNING\"}}"));

        assertEquals(VideoGenerationAdapter.Status.RUNNING, adapter.query("task-1", ctx(List.of())).status());
        assertEquals(VideoGenerationAdapter.Status.RUNNING, adapter.query("task-1", ctx(List.of())).status());
    }

    @Test
    public void testQuery_failed_carriesProviderMessage() {
        when(httpClient.execute(eq("GET"), anyString(), anyMap(), isNull()))
                .thenReturn(ok("{\"output\":{\"task_status\":\"FAILED\",\"code\":\"InvalidParameter\","
                        + "\"message\":\"The size is not match\"}}"));

        VideoGenerationAdapter.QueryResult result = adapter.query("task-1", ctx(List.of()));

        assertEquals(VideoGenerationAdapter.Status.FAILED, result.status());
        assertTrue(result.errorMsg().contains("FAILED"), result.errorMsg());
        assertTrue(result.errorMsg().contains("InvalidParameter"), result.errorMsg());
    }

    @Test
    public void testQuery_canceledAndUnknown_mapToFailed() {
        for (String status : List.of("CANCELED", "UNKNOWN")) {
            when(httpClient.execute(eq("GET"), anyString(), anyMap(), isNull()))
                    .thenReturn(ok("{\"output\":{\"task_status\":\"" + status + "\"}}"));

            VideoGenerationAdapter.QueryResult result = adapter.query("task-1", ctx(List.of()));

            assertEquals(VideoGenerationAdapter.Status.FAILED, result.status());
            assertEquals("任务状态 " + status, result.errorMsg());
        }
    }

    @Test
    public void testQuery_unknownStatus_throws() {
        when(httpClient.execute(eq("GET"), anyString(), anyMap(), isNull()))
                .thenReturn(ok("{\"output\":{\"task_status\":\"WEIRD\"}}"));

        assertThrows(RuntimeException.class, () -> adapter.query("task-1", ctx(List.of())));
    }

    @Test
    public void testQuery_succeededWithoutVideoUrl_throws() {
        when(httpClient.execute(eq("GET"), anyString(), anyMap(), isNull()))
                .thenReturn(ok("{\"output\":{\"task_status\":\"SUCCEEDED\"}}"));

        assertThrows(RuntimeException.class, () -> adapter.query("task-1", ctx(List.of())));
    }

    @Test
    public void testQuery_httpError_throws() {
        when(httpClient.execute(eq("GET"), anyString(), anyMap(), isNull()))
                .thenReturn(new VideoHttpClient.Response(500, "err"));

        assertThrows(RuntimeException.class, () -> adapter.query("task-1", ctx(List.of())));
    }

    @Test
    public void testQuery_networkException_sanitizedNoKeyLeak() {
        when(httpClient.execute(eq("GET"), anyString(), anyMap(), isNull()))
                .thenThrow(new RuntimeException("Bearer sk-abcdef1234567890"));

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> adapter.query("task-1", ctx(List.of())));

        assertFalse(ex.getMessage().contains("sk-abcdef1234567890"), ex.getMessage());
    }


    @Test
    public void testSubmit_t2vRuntimeModel_sendsRatio() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok(submitOkBody()));
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);

        adapter.submit(ctx(List.of(), null, "wan2.7-t2v-2026-06-12"));

        verify(httpClient).execute(eq("POST"), anyString(), anyMap(), body.capture());
        JSONObject parameters = JSONUtil.parseObj(body.getValue()).getJSONObject("parameters");
        assertEquals("16:9", parameters.getStr("ratio"));
    }

    @Test
    public void testSubmit_negativePromptAndSeedForwarded() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok(submitOkBody()));
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        GenerationContext c = ctx(List.of());
        c.getParams().setNegativePrompt("blurry");
        c.getParams().setSeed(12345);

        adapter.submit(c);

        verify(httpClient).execute(eq("POST"), anyString(), anyMap(), body.capture());
        JSONObject json = JSONUtil.parseObj(body.getValue());
        assertEquals("blurry", json.getJSONObject("input").getStr("negative_prompt"));
        assertEquals(12345, json.getJSONObject("parameters").getInt("seed"));
    }

    @Test
    public void testSubmit_mediaTypesFollowRoles() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok(submitOkBody()));
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        GenerationContext c = GenerationContext.builder()
                .modelId(88L).model("wan2.7-i2v-2026-04-25").apiKey("sk-test-key")
                .params(new AiGenParamsDTO())
                .refMedias(List.of(
                        new GenerationContext.RefMedia("https://img/first.png", "first_frame"),
                        new GenerationContext.RefMedia("https://aud/drive.mp3", "driving_audio")))
                .promptSnapshot("a dress rotating").build();

        adapter.submit(c);

        verify(httpClient).execute(eq("POST"), anyString(), anyMap(), body.capture());
        JSONArray media = JSONUtil.parseObj(body.getValue()).getJSONObject("input").getJSONArray("media");
        assertEquals("first_frame", media.getJSONObject(0).getStr("type"));
        assertEquals("driving_audio", media.getJSONObject(1).getStr("type"));
        assertEquals("https://aud/drive.mp3", media.getJSONObject(1).getStr("url"));
    }
}
