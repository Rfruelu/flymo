package cn.iocoder.flymo.module.flymoo.service.aigeneration.imageedit;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import cn.iocoder.flymo.framework.common.exception.ServiceException;
import cn.iocoder.flymo.module.ai.dal.dataobject.model.AiApiKeyDO;
import cn.iocoder.flymo.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.flymo.module.ai.service.model.AiApiKeyService;
import cn.iocoder.flymo.module.ai.service.model.AiModelService;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenParamsDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationTaskDO;
import cn.iocoder.flymo.module.flymoo.framework.config.FlymooProperties;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.upscale.DashScopeHttpClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_IMAGE_EDIT_FAILED;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * {@link BailianImageEditClient} 离线单元测试：mock {@link DashScopeHttpClient} + 时间 seam，
 * 校验请求体字段、付费 POST 仅一次、4xx 明确失败 / 网络·5xx·缺 task_id·超时为结果未知、
 * GET 轮询重试、失败状态、结果 URL 提取、密钥脱敏与请求快照。
 */
public class BailianImageEditClientTest {

    private static final Long MODEL_ID = 77L;
    private static final Long KEY_ID = 8L;
    private static final String API_KEY = "sk-test-secret-edit-123456";
    private static final String MODEL = "wanx2.1-imageedit";
    private static final String SUBMIT_URL =
            "https://dashscope.aliyuncs.com/api/v1/services/aigc/image2image/image-synthesis";

    private BailianImageEditClient client;
    private AiModelService aiModelService;
    private AiApiKeyService aiApiKeyService;
    private DashScopeHttpClient httpClient;
    private FlymooProperties properties;
    private AtomicLong clock;

    @BeforeEach
    public void setUp() {
        client = spy(new BailianImageEditClient());
        aiModelService = mock(AiModelService.class);
        aiApiKeyService = mock(AiApiKeyService.class);
        httpClient = mock(DashScopeHttpClient.class);
        properties = new FlymooProperties();
        properties.getAi().getUpscale().setRetry(1);
        properties.getAi().getUpscale().setPollIntervalSeconds(0);
        properties.getAi().getUpscale().setTaskTimeoutSeconds(240);
        ReflectionTestUtils.setField(client, "aiModelService", aiModelService);
        ReflectionTestUtils.setField(client, "aiApiKeyService", aiApiKeyService);
        ReflectionTestUtils.setField(client, "properties", properties);
        ReflectionTestUtils.setField(client, "httpClient", httpClient);
        lenient().when(aiModelService.getModel(MODEL_ID)).thenReturn(AiModelDO.builder()
                .id(MODEL_ID).keyId(KEY_ID).model(MODEL).build());
        lenient().when(aiApiKeyService.getApiKey(KEY_ID)).thenReturn(AiApiKeyDO.builder()
                .id(KEY_ID).apiKey(API_KEY).build());
        clock = new AtomicLong(0L);
        lenient().doAnswer(invocation -> clock.get()).when(client).nowMillis();
        lenient().doAnswer(invocation -> {
            clock.addAndGet(1000L);
            return null;
        }).when(client).sleep(anyLong());
    }

    private DashScopeHttpClient.Response ok(String body) {
        return new DashScopeHttpClient.Response(200, body);
    }

    private String submitOk(String taskId) {
        return "{\"output\":{\"task_id\":\"" + taskId + "\",\"task_status\":\"PENDING\"}}";
    }

    private String taskResult(String status, String... urls) {
        JSONObject output = new JSONObject();
        output.set("task_status", status);
        if (urls.length > 0) {
            JSONArray results = new JSONArray();
            for (String url : urls) {
                JSONObject item = new JSONObject();
                item.set("url", url);
                results.add(item);
            }
            output.set("results", results);
        }
        JSONObject root = new JSONObject();
        root.set("output", output);
        return root.toString();
    }

    private AiGenerationTaskDO task(String function) {
        AiGenParamsDTO params = new AiGenParamsDTO();
        params.setFunction(function);
        params.setBaseImageUrl("https://oss/base.png");
        params.setMaskImageUrl("https://oss/mask.png");
        params.setN(2);
        params.setSeed(42);
        params.setStrength(0.6);
        params.setTopScale(1.5);
        params.setBottomScale(1.2);
        params.setLeftScale(1.1);
        params.setRightScale(1.3);
        params.setUpscaleFactor(2);
        params.setIsSketch(true);
        AiGenerationTaskDO task = AiGenerationTaskDO.builder()
                .id(500L).modelId(MODEL_ID).params(params).promptSnapshot("make it red").build();
        task.setTenantId(9L);
        return task;
    }

    private void stubSubmitThenPoll(String submitBody, String pollBody) {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok(submitBody));
        when(httpClient.execute(eq("GET"), anyString(), anyMap(), isNull()))
                .thenReturn(ok(pollBody));
    }

    @Test
    public void testEdit_submitAndPoll_success_exactContract() {
        stubSubmitThenPoll(submitOk("task-1"),
                taskResult("SUCCEEDED", "https://oss/out-1.png", "https://oss/out-2.png"));

        List<String> urls = client.edit(task("description_edit_with_mask"), MODEL);

        assertEquals(List.of("https://oss/out-1.png", "https://oss/out-2.png"), urls);
        ArgumentCaptor<String> urlCaptor = ArgumentCaptor.forClass(String.class);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, String>> headersCaptor = ArgumentCaptor.forClass((Class) Map.class);
        ArgumentCaptor<String> bodyCaptor = ArgumentCaptor.forClass(String.class);
        verify(httpClient).execute(eq("POST"), urlCaptor.capture(), headersCaptor.capture(), bodyCaptor.capture());
        assertEquals(SUBMIT_URL, urlCaptor.getValue());
        assertEquals("Bearer " + API_KEY, headersCaptor.getValue().get("Authorization"));
        assertEquals("enable", headersCaptor.getValue().get("X-DashScope-Async"));
        JSONObject body = JSONUtil.parseObj(bodyCaptor.getValue());
        assertEquals(MODEL, body.getStr("model"));
        JSONObject input = body.getJSONObject("input");
        assertEquals("description_edit_with_mask", input.getStr("function"));
        assertEquals("make it red", input.getStr("prompt"));
        assertEquals("https://oss/base.png", input.getStr("base_image_url"));
        assertEquals("https://oss/mask.png", input.getStr("mask_image_url"));
        JSONObject parameters = body.getJSONObject("parameters");
        assertEquals(2, parameters.getInt("n"));
        assertEquals(42, parameters.getInt("seed"));
        assertEquals(0.6, parameters.getDouble("strength"));
        assertEquals(1.5, parameters.getDouble("top_scale"));
        assertEquals(1.2, parameters.getDouble("bottom_scale"));
        assertEquals(1.1, parameters.getDouble("left_scale"));
        assertEquals(1.3, parameters.getDouble("right_scale"));
        assertEquals(2, parameters.getInt("upscale_factor"));
        assertTrue(parameters.getBool("is_sketch"));
        // 仅 1 次付费 POST
        verify(httpClient, times(1)).execute(eq("POST"), anyString(), anyMap(), anyString());
    }

    @Test
    public void testEdit_pollRetry_on5xxThenSuccess() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok(submitOk("task-1")));
        when(httpClient.execute(eq("GET"), anyString(), anyMap(), isNull()))
                .thenReturn(new DashScopeHttpClient.Response(500, "err"))
                .thenReturn(ok(taskResult("SUCCEEDED", "https://oss/out.png")));

        List<String> urls = client.edit(task("description_edit"), MODEL);

        assertEquals(List.of("https://oss/out.png"), urls);
        verify(httpClient, times(2)).execute(eq("GET"), anyString(), anyMap(), isNull());
    }

    @Test
    public void testEdit_pollPendingThenSucceeded() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok(submitOk("task-1")));
        when(httpClient.execute(eq("GET"), anyString(), anyMap(), isNull()))
                .thenReturn(ok(taskResult("PENDING")))
                .thenReturn(ok(taskResult("RUNNING")))
                .thenReturn(ok(taskResult("SUCCEEDED", "https://oss/out.png")));

        List<String> urls = client.edit(task("description_edit"), MODEL);

        assertEquals(List.of("https://oss/out.png"), urls);
        verify(httpClient, times(3)).execute(eq("GET"), anyString(), anyMap(), isNull());
    }

    @Test
    public void testEdit_submit4xx_definiteFailure_noRetry() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(new DashScopeHttpClient.Response(400, "bad request"));

        ServiceException ex = assertThrows(ServiceException.class, () -> client.edit(task("description_edit"), MODEL));

        assertEquals(AI_IMAGE_EDIT_FAILED.getCode(), ex.getCode());
        assertFalse(ex.isOutcomeUnknown());
        verify(httpClient, times(1)).execute(eq("POST"), anyString(), anyMap(), anyString());
        verify(httpClient, never()).execute(eq("GET"), anyString(), anyMap(), any());
    }

    @Test
    public void testEdit_submitNetworkError_outcomeUnknown_noRetry() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenThrow(new RuntimeException("timeout " + API_KEY));

        ServiceException ex = assertThrows(ServiceException.class, () -> client.edit(task("description_edit"), MODEL));

        assertEquals(AI_IMAGE_EDIT_FAILED.getCode(), ex.getCode());
        assertTrue(ex.isOutcomeUnknown());
        assertFalse(ex.getMessage().contains(API_KEY));
        verify(httpClient, times(1)).execute(eq("POST"), anyString(), anyMap(), anyString());
    }

    @Test
    public void testEdit_submit5xx_outcomeUnknown_noRetry() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(new DashScopeHttpClient.Response(503, "unavailable"));

        ServiceException ex = assertThrows(ServiceException.class, () -> client.edit(task("description_edit"), MODEL));

        assertTrue(ex.isOutcomeUnknown());
        verify(httpClient, times(1)).execute(eq("POST"), anyString(), anyMap(), anyString());
    }

    @Test
    public void testEdit_submitMissingTaskId_outcomeUnknown() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok("{\"output\":{}}"));

        ServiceException ex = assertThrows(ServiceException.class, () -> client.edit(task("description_edit"), MODEL));

        assertTrue(ex.isOutcomeUnknown());
    }

    @Test
    public void testEdit_pollFailedStatuses_definiteFailure() {
        for (String status : List.of("FAILED", "CANCELED", "UNKNOWN")) {
            reset(httpClient);
            when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                    .thenReturn(ok(submitOk("task-1")));
            when(httpClient.execute(eq("GET"), anyString(), anyMap(), isNull()))
                    .thenReturn(ok(taskResult(status)));

            ServiceException ex = assertThrows(ServiceException.class,
                    () -> client.edit(task("description_edit"), MODEL));

            assertEquals(AI_IMAGE_EDIT_FAILED.getCode(), ex.getCode());
            assertFalse(ex.isOutcomeUnknown(), status);
        }
    }

    @Test
    public void testEdit_pollSucceededNoUrls_outcomeUnknown() {
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok(submitOk("task-1")));
        when(httpClient.execute(eq("GET"), anyString(), anyMap(), isNull()))
                .thenReturn(ok(taskResult("SUCCEEDED")));

        ServiceException ex = assertThrows(ServiceException.class, () -> client.edit(task("description_edit"), MODEL));

        assertTrue(ex.isOutcomeUnknown());
    }

    @Test
    public void testEdit_pollTimeout_outcomeUnknown() {
        properties.getAi().getUpscale().setTaskTimeoutSeconds(1);
        when(httpClient.execute(eq("POST"), anyString(), anyMap(), anyString()))
                .thenReturn(ok(submitOk("task-1")));
        when(httpClient.execute(eq("GET"), anyString(), anyMap(), isNull()))
                .thenReturn(ok(taskResult("PENDING")));

        ServiceException ex = assertThrows(ServiceException.class, () -> client.edit(task("description_edit"), MODEL));

        assertTrue(ex.isOutcomeUnknown());
        assertTrue(ex.getMessage().contains("超时"));
    }

    @Test
    public void testEdit_missingModelOrKey_definiteFailure() {
        when(aiModelService.getModel(MODEL_ID)).thenReturn(null);
        ServiceException noModel = assertThrows(ServiceException.class,
                () -> client.edit(task("description_edit"), MODEL));
        assertFalse(noModel.isOutcomeUnknown());

        when(aiModelService.getModel(MODEL_ID)).thenReturn(AiModelDO.builder()
                .id(MODEL_ID).keyId(KEY_ID).model(MODEL).build());
        when(aiApiKeyService.getApiKey(KEY_ID)).thenReturn(null);
        ServiceException noKey = assertThrows(ServiceException.class,
                () -> client.edit(task("description_edit"), MODEL));
        assertEquals(AI_IMAGE_EDIT_FAILED.getCode(), noKey.getCode());
        verifyNoInteractions(httpClient);
    }

    @Test
    public void testRequestSnapshot_matchesSubmittedFields() {
        Map<String, Object> snapshot = client.requestSnapshot(task("description_edit_with_mask"), MODEL);

        assertEquals("TongYi", snapshot.get("provider"));
        assertEquals(MODEL, snapshot.get("model"));
        assertEquals("description_edit_with_mask", snapshot.get("function"));
        assertEquals("make it red", snapshot.get("prompt"));
        assertEquals("https://oss/base.png", snapshot.get("baseImageUrl"));
        assertEquals("https://oss/mask.png", snapshot.get("maskImageUrl"));
        assertEquals(2, snapshot.get("n"));
        assertEquals(42, snapshot.get("seed"));
        assertEquals(0.6, snapshot.get("strength"));
        assertEquals(1.5, snapshot.get("topScale"));
        assertEquals(1.2, snapshot.get("bottomScale"));
        assertEquals(1.1, snapshot.get("leftScale"));
        assertEquals(1.3, snapshot.get("rightScale"));
        assertEquals(2, snapshot.get("upscaleFactor"));
        assertEquals(true, snapshot.get("isSketch"));
    }
}
