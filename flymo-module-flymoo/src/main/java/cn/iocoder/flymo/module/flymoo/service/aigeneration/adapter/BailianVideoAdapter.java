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
 * 阿里云百炼（DashScope）通义万相视频生成适配器（详设 §5.8.1，官方文档 2026-11-23 核实）。
 *
 * <p>提交 {@code POST {base}/services/aigc/video-generation/video-synthesis}，必须带
 * {@code X-DashScope-Async: enable}；请求体仅用已核实字段：{@code model}、{@code input.prompt}、
 * {@code input.media}（首/尾帧 {@code {type:first_frame|last_frame,url}}）、
 * {@code parameters.duration}；{@code parameters.ratio} 仅文生视频发送（图生视频输出比例由首帧决定，
 * 官方参数表无该字段）。查询 {@code GET {base}/tasks/{task_id}} →
 * {@code output.task_status} + {@code output.video_url}。密钥取 {@code ai_api_key}（Bearer），
 * <b>任何日志/异常都不得输出密钥</b>。</p>
 *
 * <p>不对齐暂未映射的能力：{@code audioEnabled} 在 wan2.7 无对应参数（默认自动配音），不发送；
 * {@code resolution} 取服务默认值，不发送。</p>
 *
 * <p>提交 POST 只执行一次（付费调用禁止自动重试）：4xx 为明确失败；网络异常/5xx/2xx 但缺任务 id
 * 标记 {@code outcomeUnknown}（可能已计费）。查询单次执行，传输/解析异常抛出脱敏 RuntimeException。</p>
 */
@Component
public class BailianVideoAdapter implements VideoGenerationAdapter {

    private static final String DEFAULT_BASE_URL = "https://dashscope.aliyuncs.com/api/v1";
    private static final String SUBMIT_PATH = "/services/aigc/video-generation/video-synthesis";
    private static final String TASKS_PATH = "/tasks";

    @Resource
    private VideoHttpClient httpClient;

    @Override
    public String platform() {
        return AiPlatformEnum.TONG_YI.getPlatform();
    }

    @Override
    public SubmitResult submit(GenerationContext ctx) {
        Map<String, String> headers = Map.of(
                "Authorization", "Bearer " + ctx.getApiKey(),
                "Content-Type", "application/json",
                "X-DashScope-Async", "enable");
        VideoHttpClient.Response resp;
        try {
            resp = httpClient.execute("POST", baseUrl(ctx) + SUBMIT_PATH, headers, buildSubmitBody(ctx));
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
        JSONObject output = obj.getJSONObject("output");
        String taskId = output == null ? null : output.getStr("task_id");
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
        JSONObject output = parseObj(resp.body()).getJSONObject("output");
        String status = output == null ? "" : StrUtil.nullToEmpty(output.getStr("task_status"));
        switch (status) {
            case "SUCCEEDED" -> {
                String videoUrl = output.getStr("video_url");
                if (StrUtil.isBlank(videoUrl)) {
                    throw queryFailed("查询成功但未返回 video_url");
                }
                return new QueryResult(Status.SUCCEEDED, List.of(videoUrl), null);
            }
            case "PENDING", "RUNNING" -> {
                return new QueryResult(Status.RUNNING, List.of(), null);
            }
            case "FAILED" -> {
                return new QueryResult(Status.FAILED, List.of(), failureMessage(output));
            }
            case "CANCELED", "UNKNOWN" -> {
                return new QueryResult(Status.FAILED, List.of(), "任务状态 " + status);
            }
            default -> throw queryFailed("未知任务状态 " + status);
        }
    }

    private String baseUrl(GenerationContext ctx) {
        return StrUtil.removeSuffix(StrUtil.blankToDefault(ctx.getBaseUrl(), DEFAULT_BASE_URL), "/");
    }

    private String buildSubmitBody(GenerationContext ctx) {
        JSONObject input = new JSONObject();
        input.set("prompt", StrUtil.nullToEmpty(ctx.getPromptSnapshot()));
        AiGenParamsDTO params = ctx.getParams();
        if (params != null && StrUtil.isNotBlank(params.getNegativePrompt())) {
            input.set("negative_prompt", params.getNegativePrompt());
        }
        List<GenerationContext.RefMedia> refs = ctx.getRefMedias();
        boolean hasRefs = CollUtil.isNotEmpty(refs);
        if (hasRefs) {
            JSONArray media = new JSONArray();
            for (GenerationContext.RefMedia ref : refs) {
                media.add(mediaItem(ref.url(), ref.role()));
            }
            input.set("media", media);
        }
        JSONObject parameters = new JSONObject();
        if (params != null) {
            // 官方仅 wan2.7-t2v 有 ratio 参数；wan2.7-i2v 输出比例跟随输入媒体
            if (StrUtil.startWith(ctx.getModel(), "wan2.7-t2v") && StrUtil.isNotBlank(params.getRatio())) {
                parameters.set("ratio", params.getRatio());
            }
            if (params.getDurationSeconds() != null) {
                parameters.set("duration", params.getDurationSeconds());
            }
            if (params.getSeed() != null) {
                parameters.set("seed", params.getSeed());
            }
        }
        JSONObject body = new JSONObject();
        body.set("model", ctx.getModel());
        body.set("input", input);
        body.set("parameters", parameters);
        return body.toString();
    }

    private JSONObject mediaItem(String url, String type) {
        JSONObject item = new JSONObject();
        item.set("type", type);
        item.set("url", url);
        return item;
    }

    private String failureMessage(JSONObject output) {
        String code = StrUtil.nullToEmpty(output.getStr("code"));
        String message = StrUtil.nullToEmpty(output.getStr("message"));
        String detail = (code + " " + message).trim();
        String result = StrUtil.isBlank(detail) ? "任务状态 FAILED" : "任务状态 FAILED：" + detail;
        return AiGenerationResultService.sanitize(result);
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