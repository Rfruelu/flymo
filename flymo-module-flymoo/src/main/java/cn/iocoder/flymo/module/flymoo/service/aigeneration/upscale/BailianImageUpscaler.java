package cn.iocoder.flymo.module.flymoo.service.aigeneration.upscale;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import cn.iocoder.flymo.framework.common.exception.ServiceException;
import cn.iocoder.flymo.module.ai.dal.dataobject.model.AiApiKeyDO;
import cn.iocoder.flymo.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.flymo.module.ai.service.model.AiApiKeyService;
import cn.iocoder.flymo.module.ai.service.model.AiModelService;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationCallDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationTaskDO;
import cn.iocoder.flymo.module.flymoo.framework.config.FlymooProperties;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.AiGenerationCallService;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.AiGenerationResultService;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.ImageUpscaler;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.flymo.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_UPSCALE_FAILED;

/**
 * 阿里百炼·万相通用图像编辑超分（详设 §5.8.2，官方已核实）。
 *
 * <p>付费 POST 只执行一次：4xx 明确失败；网络/5xx/2xx 无 task_id/超时为结果未知（outcomeUnknown），
 * 不自动重试。安全的 GET 轮询仍按 retry 重试网络/5xx。带任务上下文时逐图落账本：
 * 重试复用已成功的超分结果，只补跑未成功图片。密钥取 {@code ai_api_key}，禁止落日志/异常。</p>
 */
@Component
@ConditionalOnProperty(prefix = "flymoo.ai.upscale", name = "provider", havingValue = "BAILIAN", matchIfMissing = true)
@Slf4j
public class BailianImageUpscaler implements ImageUpscaler {

    private static final String BASE_URL = "https://dashscope.aliyuncs.com";
    private static final String SUBMIT_URL = BASE_URL + "/api/v1/services/aigc/image2image/image-synthesis";
    private static final String TASK_URL_PREFIX = BASE_URL + "/api/v1/tasks/";
    private static final String FUNCTION = "super_resolution";
    private static final String PROMPT = "图像超分。";

    @Resource
    private AiModelService aiModelService;

    @Resource
    private AiApiKeyService aiApiKeyService;

    @Resource
    private FlymooProperties properties;

    @Resource
    private DashScopeHttpClient httpClient;

    @Resource
    private AiGenerationCallService callService;

    @Override
    public List<String> upscale(List<String> sourceUrls, int factor) {
        return upscale(null, sourceUrls, factor);
    }

    @Override
    public List<String> upscale(AiGenerationTaskDO task, List<String> sourceUrls, int factor) {
        // factor<=1：原样返回，不发起任何远端调用（省 0.14 元/张）
        if (factor <= 1 || CollUtil.isEmpty(sourceUrls)) {
            return sourceUrls;
        }
        UpscaleContext ctx = buildContext();
        int attemptNo = task == null || task.getRetryCount() == null ? 1 : task.getRetryCount() + 1;
        List<String> out = new ArrayList<>(sourceUrls.size());
        // 逐张串行；中途失败整批抛出，但成功项已落账本可供重试复用
        for (int i = 0; i < sourceUrls.size(); i++) {
            String src = sourceUrls.get(i);
            if (task != null) {
                String reusable = callService.findReusableUpscaleUrl(task.getId(), src);
                if (StrUtil.isNotBlank(reusable)) {
                    out.add(reusable);
                    continue;
                }
            }
            AiGenerationCallDO call = task == null ? null : callService.startCall(task,
                    AiGenerationCallDO.TYPE_UPSCALE, i,
                    "task:" + task.getId() + ":up:" + attemptNo + ":" + i,
                    "TongYi", ctx.model(), src, requestSnapshot(ctx.model(), src, factor));
            String taskId = submitOnce(ctx, src, factor, call);
            String resultUrl = pollUntilDone(ctx, taskId, call);
            if (call != null) {
                callService.markSucceeded(call.getId(), taskId,
                        Map.of("task_id", taskId, "task_status", "SUCCEEDED"),
                        Map.of("result_urls", List.of(resultUrl)), List.of(resultUrl));
            }
            out.add(resultUrl);
        }
        return out;
    }

    private Map<String, Object> requestSnapshot(String model, String src, int factor) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("provider", "TongYi");
        snapshot.put("model", model);
        snapshot.put("function", FUNCTION);
        snapshot.put("prompt", PROMPT);
        snapshot.put("base_image_url", src);
        snapshot.put("upscale_factor", factor);
        snapshot.put("n", 1);
        return snapshot;
    }

    /**
     * 密钥/模型上下文：model 取 ai_model.model，apiKey 取 ai_api_key（经 key_id）。禁止落日志。
     */
    private UpscaleContext buildContext() {
        Long modelId = properties.getAi().getUpscale().getModelId();
        if (modelId == null) {
            throw upscaleFailed("超分模型未配置");
        }
        AiModelDO model = aiModelService.getModel(modelId);
        if (model == null || StrUtil.isBlank(model.getModel())) {
            throw upscaleFailed("超分模型不存在");
        }
        AiApiKeyDO key = aiApiKeyService.getApiKey(model.getKeyId());
        if (key == null || StrUtil.isBlank(key.getApiKey())) {
            throw upscaleFailed("超分模型密钥未配置");
        }
        return new UpscaleContext(model.getModel(), key.getApiKey());
    }

    /**
     * 付费提交 POST 只执行一次：4xx 明确失败；网络/5xx/解析失败/缺 task_id 结果未知。
     */
    private String submitOnce(UpscaleContext ctx, String src, int factor, AiGenerationCallDO call) {
        Map<String, String> headers = Map.of(
                "Authorization", "Bearer " + ctx.apiKey(),
                "X-DashScope-Async", "enable",
                "Content-Type", "application/json");
        DashScopeHttpClient.Response resp;
        try {
            resp = httpClient.execute("POST", SUBMIT_URL, headers,
                    buildSubmitBody(ctx.model(), src, factor));
        } catch (RuntimeException ex) {
            throw unknown(call, "提交网络异常：" + ex.getMessage());
        }
        if (!resp.isSuccess()) {
            if (resp.isServerError()) {
                throw unknown(call, "提交 HTTP " + resp.statusCode());
            }
            throw definiteFailed(call, "提交 HTTP " + resp.statusCode(), null);
        }
        JSONObject output = parseSubmitOutput(resp.body(), call);
        String taskId = output == null ? null : output.getStr("task_id");
        if (StrUtil.isBlank(taskId)) {
            throw unknown(call, "提交未返回 task_id");
        }
        return taskId;
    }

    private JSONObject parseSubmitOutput(String body, AiGenerationCallDO call) {
        try {
            JSONObject output = JSONUtil.parseObj(body).getJSONObject("output");
            if (output == null) {
                throw unknown(call, "提交响应缺少 output");
            }
            return output;
        } catch (ServiceException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw unknown(call, "提交响应解析失败");
        }
    }

    private String pollUntilDone(UpscaleContext ctx, String taskId, AiGenerationCallDO call) {
        FlymooProperties.Upscale config = properties.getAi().getUpscale();
        long deadline = nowMillis() + config.getTaskTimeoutSeconds() * 1000L;
        Map<String, String> headers = Map.of("Authorization", "Bearer " + ctx.apiKey());
        String url = TASK_URL_PREFIX + taskId;
        while (true) {
            DashScopeHttpClient.Response resp = executePollWithRetry(url, headers, call);
            JSONObject output = parsePollOutput(resp.body(), call);
            String status = StrUtil.nullToEmpty(output.getStr("task_status"));
            switch (status) {
                case "SUCCEEDED" -> {
                    return firstResultUrl(output, call);
                }
                case "FAILED", "CANCELED", "UNKNOWN" ->
                        throw definiteFailed(call, "任务状态 " + status,
                                Map.of("task_id", taskId, "task_status", status));
                case "PENDING", "RUNNING" -> {
                    // 继续轮询
                }
                default -> throw definiteFailed(call, "未知任务状态 " + status,
                        Map.of("task_id", taskId, "task_status", status));
            }
            if (nowMillis() >= deadline) {
                throw unknown(call, "轮询超时（" + config.getTaskTimeoutSeconds() + "s）");
            }
            sleep(config.getPollIntervalSeconds() * 1000L);
        }
    }

    /**
     * 安全的查询 GET：仅网络异常/5xx 重试 retry 次；耗尽仍无法确认状态 → 结果未知。
     */
    private DashScopeHttpClient.Response executePollWithRetry(String url, Map<String, String> headers,
                                                              AiGenerationCallDO call) {
        int retry = Math.max(0, properties.getAi().getUpscale().getRetry());
        int attempts = 1 + retry;
        for (int i = 0; i < attempts; i++) {
            DashScopeHttpClient.Response resp;
            try {
                resp = httpClient.execute("GET", url, headers, null);
            } catch (RuntimeException ex) {
                if (i < attempts - 1) {
                    continue;
                }
                throw unknown(call, "查询网络异常：" + ex.getMessage());
            }
            if (resp.isSuccess()) {
                return resp;
            }
            if (resp.isServerError() && i < attempts - 1) {
                continue;
            }
            if (resp.isServerError()) {
                throw unknown(call, "查询 HTTP " + resp.statusCode());
            }
            throw unknown(call, "查询 HTTP " + resp.statusCode());
        }
        throw unknown(call, "查询重试耗尽");
    }

    private JSONObject parsePollOutput(String body, AiGenerationCallDO call) {
        try {
            JSONObject output = JSONUtil.parseObj(body).getJSONObject("output");
            if (output == null) {
                throw unknown(call, "查询响应缺少 output");
            }
            return output;
        } catch (ServiceException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw unknown(call, "查询响应解析失败");
        }
    }

    private String firstResultUrl(JSONObject output, AiGenerationCallDO call) {
        JSONArray results = output.getJSONArray("results");
        if (results == null || results.isEmpty()) {
            throw unknown(call, "查询成功但未返回结果 URL");
        }
        String url = results.getJSONObject(0).getStr("url");
        if (StrUtil.isBlank(url)) {
            throw unknown(call, "查询成功但结果 URL 为空");
        }
        return url;
    }

    private String buildSubmitBody(String model, String src, int factor) {
        JSONObject input = new JSONObject();
        input.set("function", FUNCTION);
        input.set("prompt", PROMPT);
        input.set("base_image_url", src);
        JSONObject parameters = new JSONObject();
        parameters.set("upscale_factor", factor);
        parameters.set("n", 1);
        JSONObject body = new JSONObject();
        body.set("model", model);
        body.set("input", input);
        body.set("parameters", parameters);
        return body.toString();
    }

    private ServiceException definiteFailed(AiGenerationCallDO call, String detail, Object responseSnapshot) {
        if (call != null) {
            callService.markFailed(call.getId(), responseSnapshot, detail);
        }
        return upscaleFailed(detail);
    }

    private ServiceException unknown(AiGenerationCallDO call, String detail) {
        if (call != null) {
            callService.markOutcomeUnknown(call.getId(), null, detail);
        }
        return upscaleUnknown(detail);
    }

    /**
     * 统一失败异常：错误码 AI_UPSCALE_FAILED，message 标注「超分阶段」并脱敏（绝不输出密钥）。
     */
    private ServiceException upscaleFailed(String detail) {
        return exception0(AI_UPSCALE_FAILED.getCode(), "超分阶段：{}",
                AiGenerationResultService.sanitize(detail));
    }

    private ServiceException upscaleUnknown(String detail) {
        return upscaleFailed(detail).asOutcomeUnknown();
    }

    /**
     * 时间 seam：单测可 spy 覆盖，离线确定性验证超时。
     */
    protected long nowMillis() {
        return System.currentTimeMillis();
    }

    /**
     * 轮询间隔 seam：单测可 spy 覆盖为 no-op，避免真实等待。
     */
    protected void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw upscaleFailed("轮询被中断");
        }
    }

    private record UpscaleContext(String model, String apiKey) {
    }

}
