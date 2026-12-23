package cn.iocoder.flymo.module.flymoo.service.aigeneration.adapter;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import cn.iocoder.flymo.framework.common.exception.ServiceException;
import cn.iocoder.flymo.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenParamsDTO;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.AiGenerationResultService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

import static cn.iocoder.flymo.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_SUBMIT_FAILED;

/**
 * 火山方舟 Seedance 视频生成适配器（详设 §5.8.1，官方已核实）。
 *
 * <p>提交 {@code POST /contents/generations/tasks} → 任务 {@code id}；查询 {@code GET .../tasks/{id}} →
 * {@code status} + {@code content.video_url}。请求体仅用已核实字段：{@code model}、{@code content}
 * （text 提示词 + 首/尾帧 image_url）、{@code duration}、{@code ratio}、{@code generate_audio}。
 * 密钥取 {@code ai_api_key}（Bearer），<b>任何日志/异常都不得输出密钥</b>。</p>
 *
 * <p>提交 POST 只执行一次（付费调用禁止自动重试）：4xx 为明确失败；网络异常/5xx/2xx 但缺任务 id
 * 标记 {@code outcomeUnknown}（可能已计费）。查询单次执行，异常交由轮询退避重试。</p>
 */
@Component
public class SeedanceVideoAdapter implements VideoGenerationAdapter {

    private static final String DEFAULT_BASE_URL = "https://ark.cn-beijing.volces.com/api/v3";
    private static final String TASKS_PATH = "/contents/generations/tasks";

    @Resource
    private VideoHttpClient httpClient;

    @Override
    public String platform() {
        return AiPlatformEnum.DOU_BAO.getPlatform();
    }

    @Override
    public SubmitResult submit(GenerationContext ctx) {
        Map<String, String> headers = Map.of(
                "Authorization", "Bearer " + ctx.getApiKey(),
                "Content-Type", "application/json");
        VideoHttpClient.Response resp;
        try {
            resp = httpClient.execute("POST", baseUrl(ctx) + TASKS_PATH, headers, buildSubmitBody(ctx));
        } catch (RuntimeException ex) {
            throw submitUnknown("网络异常：" + ex.getMessage());
        }
        if (!resp.isSuccess()) {
            if (resp.isServerError()) {
                throw submitUnknown("HTTP " + resp.statusCode());
            }
            throw submitFailed("HTTP " + resp.statusCode());
        }
        JSONObject obj = parseSubmitObj(resp.body());
        String taskId = obj.getStr("id");
        if (StrUtil.isBlank(taskId)) {
            throw submitUnknown("提交未返回任务 id");
        }
        return new SubmitResult(taskId, false, List.of());
    }

    @Override
    public QueryResult query(String externalTaskId, GenerationContext ctx) {
        Map<String, String> headers = Map.of("Authorization", "Bearer " + ctx.getApiKey());
        String url = baseUrl(ctx) + TASKS_PATH + "/" + externalTaskId;
        VideoHttpClient.Response resp;
        try {
            resp = httpClient.execute("GET", url, headers, null);
        } catch (RuntimeException ex) {
            throw queryFailed("查询网络异常：" + ex.getMessage());
        }
        if (!resp.isSuccess()) {
            throw queryFailed("查询 HTTP " + resp.statusCode());
        }
        JSONObject obj = parseObj(resp.body());
        String status = StrUtil.nullToEmpty(obj.getStr("status"));
        switch (status) {
            case "succeeded" -> {
                JSONObject content = obj.getJSONObject("content");
                String videoUrl = content == null ? null : content.getStr("video_url");
                if (StrUtil.isBlank(videoUrl)) {
                    throw queryFailed("查询成功但未返回 video_url");
                }
                return new QueryResult(Status.SUCCEEDED, List.of(videoUrl), null);
            }
            case "queued", "running" -> {
                return new QueryResult(Status.RUNNING, List.of(), null);
            }
            case "failed", "cancelled", "expired" -> {
                return new QueryResult(Status.FAILED, List.of(), "任务状态 " + status);
            }
            default -> throw queryFailed("未知任务状态 " + status);
        }
    }

    private String baseUrl(GenerationContext ctx) {
        return StrUtil.removeSuffix(StrUtil.blankToDefault(ctx.getBaseUrl(), DEFAULT_BASE_URL), "/");
    }

    private String buildSubmitBody(GenerationContext ctx) {
        JSONArray content = new JSONArray();
        JSONObject text = new JSONObject();
        text.set("type", "text");
        text.set("text", StrUtil.nullToEmpty(ctx.getPromptSnapshot()));
        content.add(text);
        List<GenerationContext.RefMedia> refs = ctx.getRefMedias();
        if (CollUtil.isNotEmpty(refs)) {
            for (GenerationContext.RefMedia ref : refs) {
                content.add(refContent(ref));
            }
        }
        JSONObject body = new JSONObject();
        body.set("model", ctx.getModel());
        body.set("content", content);
        AiGenParamsDTO params = ctx.getParams();
        if (params != null) {
            body.set("duration", params.getDurationSeconds());
            body.set("ratio", params.getRatio());
            body.set("generate_audio", Boolean.TRUE.equals(params.getAudioEnabled()));
        }
        return body.toString();
    }

    private JSONObject refContent(GenerationContext.RefMedia ref) {
        String role = StrUtil.nullToEmpty(ref.role());
        String type = switch (role) {
            case "first_frame", "last_frame", "reference_image" -> "image_url";
            case "reference_video" -> "video_url";
            case "reference_audio" -> "audio_url";
            default -> throw submitFailed("不支持的参考素材角色：" + role);
        };
        JSONObject mediaUrl = new JSONObject();
        mediaUrl.set("url", ref.url());
        JSONObject item = new JSONObject();
        item.set("type", type);
        item.set(type, mediaUrl);
        item.set("role", role);
        return item;
    }

    private JSONObject parseSubmitObj(String body) {
        try {
            return JSONUtil.parseObj(body);
        } catch (RuntimeException ex) {
            throw submitUnknown("响应解析失败");
        }
    }

    private JSONObject parseObj(String body) {
        try {
            return JSONUtil.parseObj(body);
        } catch (RuntimeException ex) {
            throw submitFailed("响应解析失败");
        }
    }

    private ServiceException submitFailed(String detail) {
        return exception0(AI_SUBMIT_FAILED.getCode(), "视频提交失败：{}",
                AiGenerationResultService.sanitize(detail));
    }

    private ServiceException submitUnknown(String detail) {
        return submitFailed(detail).asOutcomeUnknown();
    }

    private RuntimeException queryFailed(String detail) {
        return new RuntimeException(AiGenerationResultService.sanitize(detail));
    }

}