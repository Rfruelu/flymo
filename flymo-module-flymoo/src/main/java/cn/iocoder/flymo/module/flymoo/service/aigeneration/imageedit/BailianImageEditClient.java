package cn.iocoder.flymo.module.flymoo.service.aigeneration.imageedit;

import cn.hutool.core.util.StrUtil;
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
import cn.iocoder.flymo.module.flymoo.service.aigeneration.AiGenerationResultService;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.upscale.DashScopeHttpClient;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.flymo.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_IMAGE_EDIT_FAILED;

/**
 * 阿里百炼·万相通用图像编辑客户端（详设 §5.8.2，官方已核实）。
 *
 * <p>付费 POST 只执行一次：4xx 明确失败；网络/5xx/2xx 无 task_id/超时为结果未知（outcomeUnknown），
 * 不自动重试。安全的 GET 轮询按 retry 重试网络/5xx。仅下发能力矩阵已核实字段：
 * function/base_image_url/mask_image_url/n/seed/strength/top_scale/bottom_scale/left_scale/right_scale/
 * upscale_factor/is_sketch。密钥取 ai_api_key，禁止落日志/异常。</p>
 */
@Component
public class BailianImageEditClient {

    private static final String BASE_URL = "https://dashscope.aliyuncs.com";
    private static final String SUBMIT_URL = BASE_URL + "/api/v1/services/aigc/image2image/image-synthesis";
    private static final String TASK_URL_PREFIX = BASE_URL + "/api/v1/tasks/";

    @Resource
    private AiModelService aiModelService;

    @Resource
    private AiApiKeyService aiApiKeyService;

    @Resource
    private FlymooProperties properties;

    @Resource
    private DashScopeHttpClient httpClient;

    /**
     * 执行一次图像编辑（提交 + 轮询），返回结果 URL 列表。
     */
    public List<String> edit(AiGenerationTaskDO task, String modelCode) {
        AiGenParamsDTO params = task.getParams() == null ? new AiGenParamsDTO() : task.getParams();
        EditContext ctx = buildContext(task.getModelId(), modelCode);
        String taskId = submitOnce(ctx, params, task.getPromptSnapshot());
        return pollUntilDone(ctx, taskId);
    }

    /**
     * 实际下发请求快照（与 {@link #buildSubmitBody} 的输入/参数一致），供调用账本追溯。
     */
    public Map<String, Object> requestSnapshot(AiGenerationTaskDO task, String modelCode) {
        AiGenParamsDTO params = task.getParams() == null ? new AiGenParamsDTO() : task.getParams();
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("provider", "TongYi");
        snapshot.put("model", modelCode);
        snapshot.put("function", params.getFunction());
        snapshot.put("prompt", task.getPromptSnapshot());
        snapshot.put("baseImageUrl", params.getBaseImageUrl());
        if (StrUtil.isNotBlank(params.getMaskImageUrl())) {
            snapshot.put("maskImageUrl", params.getMaskImageUrl());
        }
        snapshot.put("n", params.getN() == null ? 1 : params.getN());
        if (params.getSeed() != null) {
            snapshot.put("seed", params.getSeed());
        }
        if (params.getStrength() != null) {
            snapshot.put("strength", params.getStrength());
        }
        putIfNotNull(snapshot, "topScale", params.getTopScale());
        putIfNotNull(snapshot, "bottomScale", params.getBottomScale());
        putIfNotNull(snapshot, "leftScale", params.getLeftScale());
        putIfNotNull(snapshot, "rightScale", params.getRightScale());
        putIfNotNull(snapshot, "upscaleFactor", params.getUpscaleFactor());
        putIfNotNull(snapshot, "isSketch", params.getIsSketch());
        return snapshot;
    }

    private void putIfNotNull(Map<String, Object> snapshot, String key, Object value) {
        if (value != null) {
            snapshot.put(key, value);
        }
    }

    private EditContext buildContext(Long modelId, String modelCode) {
        if (modelId == null || StrUtil.isBlank(modelCode)) {
            throw editFailed("编辑模型未配置");
        }
        AiModelDO model = aiModelService.getModel(modelId);
        if (model == null || StrUtil.isBlank(model.getModel())) {
            throw editFailed("编辑模型不存在");
        }
        AiApiKeyDO key = aiApiKeyService.getApiKey(model.getKeyId());
        if (key == null || StrUtil.isBlank(key.getApiKey())) {
            throw editFailed("编辑模型密钥未配置");
        }
        return new EditContext(model.getModel(), key.getApiKey());
    }

    private String submitOnce(EditContext ctx, AiGenParamsDTO params, String prompt) {
        Map<String, String> headers = Map.of(
                "Authorization", "Bearer " + ctx.apiKey(),
                "X-DashScope-Async", "enable",
                "Content-Type", "application/json");
        DashScopeHttpClient.Response resp;
        try {
            resp = httpClient.execute("POST", SUBMIT_URL, headers, buildSubmitBody(ctx.model(), params, prompt));
        } catch (RuntimeException ex) {
            throw editUnknown("提交网络异常：" + ex.getMessage());
        }
        if (!resp.isSuccess()) {
            if (resp.isServerError()) {
                throw editUnknown("提交 HTTP " + resp.statusCode());
            }
            throw editFailed("提交 HTTP " + resp.statusCode());
        }
        JSONObject output = parseOutput(resp.body(), "提交响应解析失败");
        String taskId = output == null ? null : output.getStr("task_id");
        if (StrUtil.isBlank(taskId)) {
            throw editUnknown("提交未返回 task_id");
        }
        return taskId;
    }

    private String buildSubmitBody(String model, AiGenParamsDTO params, String prompt) {
        JSONObject input = new JSONObject();
        input.set("function", params.getFunction());
        input.set("prompt", StrUtil.nullToEmpty(prompt));
        input.set("base_image_url", params.getBaseImageUrl());
        if (StrUtil.isNotBlank(params.getMaskImageUrl())) {
            input.set("mask_image_url", params.getMaskImageUrl());
        }
        JSONObject parameters = new JSONObject();
        parameters.set("n", params.getN() == null ? 1 : params.getN());
        if (params.getSeed() != null) {
            parameters.set("seed", params.getSeed());
        }
        if (params.getStrength() != null) {
            parameters.set("strength", params.getStrength());
        }
        if (params.getTopScale() != null) {
            parameters.set("top_scale", params.getTopScale());
        }
        if (params.getBottomScale() != null) {
            parameters.set("bottom_scale", params.getBottomScale());
        }
        if (params.getLeftScale() != null) {
            parameters.set("left_scale", params.getLeftScale());
        }
        if (params.getRightScale() != null) {
            parameters.set("right_scale", params.getRightScale());
        }
        if (params.getUpscaleFactor() != null) {
            parameters.set("upscale_factor", params.getUpscaleFactor());
        }
        if (params.getIsSketch() != null) {
            parameters.set("is_sketch", params.getIsSketch());
        }
        JSONObject body = new JSONObject();
        body.set("model", model);
        body.set("input", input);
        body.set("parameters", parameters);
        return body.toString();
    }

    private List<String> pollUntilDone(EditContext ctx, String taskId) {
        FlymooProperties.Upscale config = properties.getAi().getUpscale();
        long deadline = nowMillis() + config.getTaskTimeoutSeconds() * 1000L;
        Map<String, String> headers = Map.of("Authorization", "Bearer " + ctx.apiKey());
        String url = TASK_URL_PREFIX + taskId;
        while (true) {
            DashScopeHttpClient.Response resp = executePollWithRetry(url, headers);
            JSONObject output = parseOutput(resp.body(), "查询响应解析失败");
            String status = StrUtil.nullToEmpty(output == null ? null : output.getStr("task_status"));
            switch (status) {
                case "SUCCEEDED" -> {
                    return resultUrls(output);
                }
                case "FAILED", "CANCELED", "UNKNOWN" -> throw editFailed("任务状态 " + status);
                case "PENDING", "RUNNING" -> {
                    // 继续轮询
                }
                default -> throw editFailed("未知任务状态 " + status);
            }
            if (nowMillis() >= deadline) {
                throw editUnknown("轮询超时（" + config.getTaskTimeoutSeconds() + "s）");
            }
            sleep(config.getPollIntervalSeconds() * 1000L);
        }
    }

    private DashScopeHttpClient.Response executePollWithRetry(String url, Map<String, String> headers) {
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
                throw editUnknown("查询网络异常：" + ex.getMessage());
            }
            if (resp.isSuccess()) {
                return resp;
            }
            if (resp.isServerError() && i < attempts - 1) {
                continue;
            }
            throw editUnknown("查询 HTTP " + resp.statusCode());
        }
        throw editUnknown("查询重试耗尽");
    }

    private JSONObject parseOutput(String body, String errorDetail) {
        try {
            JSONObject root = JSONUtil.parseObj(body);
            JSONObject output = root.getJSONObject("output");
            if (output == null) {
                throw editUnknown("响应缺少 output");
            }
            return output;
        } catch (ServiceException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw editUnknown(errorDetail);
        }
    }

    private List<String> resultUrls(JSONObject output) {
        JSONArray results = output.getJSONArray("results");
        if (results == null || results.isEmpty()) {
            throw editUnknown("查询成功但未返回结果 URL");
        }
        List<String> urls = new ArrayList<>();
        for (int i = 0; i < results.size(); i++) {
            String url = results.getJSONObject(i).getStr("url");
            if (StrUtil.isNotBlank(url)) {
                urls.add(url);
            }
        }
        if (urls.isEmpty()) {
            throw editUnknown("查询成功但结果 URL 为空");
        }
        return urls;
    }

    private ServiceException editFailed(String detail) {
        return exception0(AI_IMAGE_EDIT_FAILED.getCode(), "图片编辑阶段：{}",
                AiGenerationResultService.sanitize(detail));
    }

    private ServiceException editUnknown(String detail) {
        return editFailed(detail).asOutcomeUnknown();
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
            throw editFailed("轮询被中断");
        }
    }

    private record EditContext(String model, String apiKey) {
    }

}
