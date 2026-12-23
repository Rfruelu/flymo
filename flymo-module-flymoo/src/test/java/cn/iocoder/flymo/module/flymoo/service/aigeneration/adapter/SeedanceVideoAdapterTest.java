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
 * {@link SeedanceVideoAdapter} 的单元测试（mock {@link VideoHttpClient} seam，离线）：
 * 提交/查询字段映射、首尾帧、5xx/网络重试、4xx 不重试、状态映射、密钥脱敏（详设 §5.8.1 / §7.3 / §8.3）
 */
public class SeedanceVideoAdapterTest extends BaseMockitoUnitTest {

    private static final String SUBMIT_URL = "https://ark.cn-beijing.volces.com/api/v3/contents/generations/tasks";

    @InjectMocks
    private SeedanceVideoAdapter adapter;

    @Mock
    private VideoHttpClient httpClient;

    @Spy
    private FlymooProperties properties = new FlymooProperties();

    private GenerationContext ctx(List<String> refs) {
        java.util.List<GenerationContext.RefMedia> medias = new java.util.ArrayList<>();
        for (int i = 0; i < refs.size(); i++) {
            String role = i == 0 ? "first_frame" : (i == 1 ? "last_frame" : "reference_image");
            medias.add(new GenerationContext.RefMedia(refs.get(i), role));
        }
        return ctxMedia(medias);
    }

    private GenerationContext ctxMedia(java.util.List<GenerationContext.RefMedia> medias) {
        AiGenParamsDTO params = new AiGenParamsDTO();
        params.setDurationSeconds(5);
        params.setRatio("16:9");
        params.setAudioEnabled(true);
        return GenerationContext.builder()
                .modelId(66L).model("seedance-1-0").apiKey("sk-test-key")
                .baseUrl("https://ark.cn-beijing.volces.com/api/v3")
                .params(params).refMedias(medias).promptSnapshot("a dress rotating")
                .build();
    }

    private VideoHttpClient.Response ok(String body) {
        return new VideoHttpClient.Response(200, body);
    }

    // ========== platform ==========

    @Test
    public void testPlatform_isDouBao() {
        assertEquals(AiPlatformEnum.DOU_BAO.getPlatform(), adapter.platform());
    }

    // ========== submit ==========

    @Test
    public void testSubmit_success_returnsTaskIdNotImmediatelyDone() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok("{\"id\":\"cgt-123\"}"));

        VideoGenerationAdapter.SubmitResult result = adapter.submit(ctx(List.of()));

        assertEquals("cgt-123", result.externalTaskId());
        assertFalse(result.immediatelyDone());
        assertTrue(result.resultUrls().isEmpty());
        ArgumentCaptor<String> url = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Map<String, String>> headers = ArgumentCaptor.forClass(Map.class);
        verify(httpClient).execute(eq("POST"), url.capture(), headers.capture(), anyString());
        assertEquals(SUBMIT_URL, url.getValue());
        assertTrue(headers.getValue().get("Authorization").startsWith("Bearer "));
    }

    @Test
    public void testSubmit_bodyContainsVerifiedFields() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok("{\"id\":\"cgt-1\"}"));
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);

        adapter.submit(ctx(List.of()));

        verify(httpClient).execute(eq("POST"), anyString(), anyMap(), body.capture());
        JSONObject json = JSONUtil.parseObj(body.getValue());
        assertEquals("seedance-1-0", json.getStr("model"));
        assertEquals(5, json.getInt("duration"));
        assertEquals("16:9", json.getStr("ratio"));
        assertTrue(json.getBool("generate_audio"));
        JSONArray content = json.getJSONArray("content");
        assertEquals("text", content.getJSONObject(0).getStr("type"));
        assertEquals("a dress rotating", content.getJSONObject(0).getStr("text"));
    }

    @Test
    public void testSubmit_firstAndLastFrameRoles() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok("{\"id\":\"cgt-1\"}"));
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);

        adapter.submit(ctx(List.of("https://img/first.png", "https://img/last.png")));

        verify(httpClient).execute(eq("POST"), anyString(), anyMap(), body.capture());
        JSONArray content = JSONUtil.parseObj(body.getValue()).getJSONArray("content");
        // content[0]=text，[1]=首帧，[2]=尾帧
        JSONObject first = content.getJSONObject(1);
        assertEquals("image_url", first.getStr("type"));
        assertEquals("first_frame", first.getStr("role"));
        assertEquals("https://img/first.png", first.getJSONObject("image_url").getStr("url"));
        JSONObject last = content.getJSONObject(2);
        assertEquals("last_frame", last.getStr("role"));
        assertEquals("https://img/last.png", last.getJSONObject("image_url").getStr("url"));
    }

    @Test
    public void testSubmit_singleRef_onlyFirstFrame() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok("{\"id\":\"cgt-1\"}"));
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);

        adapter.submit(ctx(List.of("https://img/only.png")));

        verify(httpClient).execute(eq("POST"), anyString(), anyMap(), body.capture());
        JSONArray content = JSONUtil.parseObj(body.getValue()).getJSONArray("content");
        assertEquals(2, content.size());
        assertEquals("first_frame", content.getJSONObject(1).getStr("role"));
    }

    @Test
    public void testSubmit_audioDisabledFalse() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok("{\"id\":\"cgt-1\"}"));
        GenerationContext c = ctx(List.of());
        c.getParams().setAudioEnabled(null);
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);

        adapter.submit(c);

        verify(httpClient).execute(eq("POST"), anyString(), anyMap(), body.capture());
        assertFalse(JSONUtil.parseObj(body.getValue()).getBool("generate_audio"));
    }

    @Test
    public void testSubmit_noId_throwsOutcomeUnknown() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString())).thenReturn(ok("{}"));

        ServiceException ex = assertThrows(ServiceException.class, () -> adapter.submit(ctx(List.of())));
        assertEquals(AI_SUBMIT_FAILED.getCode(), ex.getCode());
        assertTrue(ex.isOutcomeUnknown());
    }

    @Test
    public void testSubmit_4xx_noRetry_definiteFailed() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(new VideoHttpClient.Response(400, "{\"error\":\"bad\"}"));

        ServiceException ex = assertThrows(ServiceException.class, () -> adapter.submit(ctx(List.of())));
        assertEquals(AI_SUBMIT_FAILED.getCode(), ex.getCode());
        assertFalse(ex.isOutcomeUnknown());

        verify(httpClient, times(1)).execute(eq("POST"), anyString(), anyMap(), anyString());
    }

    @Test
    public void testSubmit_5xx_singleAttemptOutcomeUnknown() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(new VideoHttpClient.Response(500, "err"), ok("{\"id\":\"cgt-2\"}"));

        ServiceException ex = assertThrows(ServiceException.class, () -> adapter.submit(ctx(List.of())));
        assertEquals(AI_SUBMIT_FAILED.getCode(), ex.getCode());
        assertTrue(ex.isOutcomeUnknown());
        // 付费 POST 不自动重试，避免重复计费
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
    public void testSubmit_baseUrlTrailingSlashTrimmed() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok("{\"id\":\"cgt-1\"}"));
        GenerationContext c = ctx(List.of());
        c.setBaseUrl("https://ark.example.com/api/v3/");
        ArgumentCaptor<String> url = ArgumentCaptor.forClass(String.class);

        adapter.submit(c);

        verify(httpClient).execute(eq("POST"), url.capture(), anyMap(), anyString());
        assertEquals("https://ark.example.com/api/v3/contents/generations/tasks", url.getValue());
    }

    @Test
    public void testSubmit_blankBaseUrl_usesDefault() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok("{\"id\":\"cgt-1\"}"));
        GenerationContext c = ctx(List.of());
        c.setBaseUrl(null);
        ArgumentCaptor<String> url = ArgumentCaptor.forClass(String.class);

        adapter.submit(c);

        verify(httpClient).execute(eq("POST"), url.capture(), anyMap(), anyString());
        assertEquals(SUBMIT_URL, url.getValue());
    }

    // ========== query ==========

    @Test
    public void testQuery_succeeded_returnsVideoUrl() {
        when(httpClient.execute(eq("GET"), anyString(), anyMap(), isNull()))
                .thenReturn(ok("{\"status\":\"succeeded\",\"content\":{\"video_url\":\"https://v.mp4\"}}"));
        ArgumentCaptor<String> url = ArgumentCaptor.forClass(String.class);

        VideoGenerationAdapter.QueryResult result = adapter.query("cgt-123", ctx(List.of()));

        assertEquals(VideoGenerationAdapter.Status.SUCCEEDED, result.status());
        assertEquals(List.of("https://v.mp4"), result.resultUrls());
        assertNull(result.errorMsg());
        verify(httpClient).execute(eq("GET"), url.capture(), anyMap(), isNull());
        assertEquals(SUBMIT_URL + "/cgt-123", url.getValue());
    }

    @Test
    public void testQuery_runningAndQueued_mapToRunning() {
        when(httpClient.execute(eq("GET"), anyString(), anyMap(), isNull()))
                .thenReturn(ok("{\"status\":\"running\"}"), ok("{\"status\":\"queued\"}"));

        assertEquals(VideoGenerationAdapter.Status.RUNNING, adapter.query("cgt-1", ctx(List.of())).status());
        assertEquals(VideoGenerationAdapter.Status.RUNNING, adapter.query("cgt-1", ctx(List.of())).status());
    }

    @Test
    public void testQuery_failedCancelledExpired_mapToFailed() {
        for (String status : List.of("failed", "cancelled", "expired")) {
            when(httpClient.execute(eq("GET"), anyString(), anyMap(), isNull()))
                    .thenReturn(ok("{\"status\":\"" + status + "\"}"));

            VideoGenerationAdapter.QueryResult result = adapter.query("cgt-1", ctx(List.of()));

            assertEquals(VideoGenerationAdapter.Status.FAILED, result.status());
            assertEquals("任务状态 " + status, result.errorMsg());
        }
    }

    @Test
    public void testQuery_unknownStatus_throws() {
        when(httpClient.execute(eq("GET"), anyString(), anyMap(), isNull()))
                .thenReturn(ok("{\"status\":\"weird\"}"));

        assertThrows(RuntimeException.class, () -> adapter.query("cgt-1", ctx(List.of())));
    }

    @Test
    public void testQuery_succeededWithoutVideoUrl_throws() {
        when(httpClient.execute(eq("GET"), anyString(), anyMap(), isNull()))
                .thenReturn(ok("{\"status\":\"succeeded\",\"content\":{}}"));

        assertThrows(RuntimeException.class, () -> adapter.query("cgt-1", ctx(List.of())));
    }

    @Test
    public void testQuery_httpError_throws() {
        when(httpClient.execute(eq("GET"), anyString(), anyMap(), isNull()))
                .thenReturn(new VideoHttpClient.Response(500, "err"));

        assertThrows(RuntimeException.class, () -> adapter.query("cgt-1", ctx(List.of())));
    }

    @Test
    public void testQuery_networkException_sanitizedNoKeyLeak() {
        when(httpClient.execute(eq("GET"), anyString(), anyMap(), isNull()))
                .thenThrow(new RuntimeException("Bearer sk-abcdef1234567890"));

        RuntimeException ex = assertThrows(RuntimeException.class, () -> adapter.query("cgt-1", ctx(List.of())));

        assertFalse(ex.getMessage().contains("sk-abcdef1234567890"), ex.getMessage());
    }


    @Test
    public void testSubmit_referenceRoles_contentTypeMapping() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok("{\"id\":\"cgt-1\"}"));
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);

        adapter.submit(ctxMedia(List.of(
                new GenerationContext.RefMedia("https://img/a.png", "reference_image"),
                new GenerationContext.RefMedia("https://vid/b.mp4", "reference_video"),
                new GenerationContext.RefMedia("https://aud/c.mp3", "reference_audio"))));

        verify(httpClient).execute(eq("POST"), anyString(), anyMap(), body.capture());
        JSONArray content = JSONUtil.parseObj(body.getValue()).getJSONArray("content");
        assertEquals(4, content.size());
        assertEquals("image_url", content.getJSONObject(1).getStr("type"));
        assertEquals("reference_image", content.getJSONObject(1).getStr("role"));
        assertEquals("https://img/a.png", content.getJSONObject(1).getJSONObject("image_url").getStr("url"));
        assertEquals("video_url", content.getJSONObject(2).getStr("type"));
        assertEquals("reference_video", content.getJSONObject(2).getStr("role"));
        assertEquals("https://vid/b.mp4", content.getJSONObject(2).getJSONObject("video_url").getStr("url"));
        assertEquals("audio_url", content.getJSONObject(3).getStr("type"));
        assertEquals("reference_audio", content.getJSONObject(3).getStr("role"));
        assertEquals("https://aud/c.mp3", content.getJSONObject(3).getJSONObject("audio_url").getStr("url"));
    }

    @Test
    public void testSubmit_unknownRefRole_throwsSubmitFailed() {
        ServiceException ex = assertThrows(ServiceException.class, () -> adapter.submit(ctxMedia(List.of(
                new GenerationContext.RefMedia("https://img/a.png", "unknown_role")))));
        assertEquals(AI_SUBMIT_FAILED.getCode(), ex.getCode());
    }
}
