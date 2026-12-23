package cn.iocoder.flymo.module.flymoo.service.prompt;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import cn.iocoder.flymo.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.flymo.module.ai.enums.model.AiModelTypeEnum;
import cn.iocoder.flymo.module.ai.service.model.AiModelService;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptAssistReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptAssistRespDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationCallDO;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.AiGenerationCallService;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.AiGenerationResultService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * AI 提示词辅助扩写 Service 实现：调用 ChatModel 生成结构化建议并计入 AI 调用账本；
 * 任何失败/超时仅降级回退原文，不抛错、不写业务表。
 */
@Service
@Slf4j
@Validated
public class PromptAssistServiceImpl implements PromptAssistService {

    private static final String SYSTEM_PROMPT = """
            你是电商服装视觉提示词助手。请把运营的中文需求扩写为可直接用于文生图/视频模型的结构化提示词建议。
            只输出一个 JSON 对象，不要输出 Markdown 代码块或额外解释。JSON 字段固定为：
            subject（主体）、color（颜色）、fabric（面料）、scene（场景）、light（光线）、
            composition（构图）、action（动作）、negativePrompt（负面词）、prompt（整合后的完整正向提示词）。
            要求：中文或英文均可，忠实于原始需求，不臆造品牌与图中文字，不输出任何 API-Key、密钥或凭证信息。
            """;

    private static final String MESSAGE_SUCCESS = "已生成提示词建议，请人工确认后使用";
    private static final String MESSAGE_DEGRADED = "AI 辅助扩写暂不可用，已回退原始提示词";

    @Resource
    private AiModelService aiModelService;

    @Resource
    private AiGenerationCallService callService;

    @Value("${flymoo.prompt-assist.timeout-seconds:15}")
    private long timeoutSeconds = 15;

    @Override
    public PromptAssistRespDTO assist(PromptAssistReqDTO req) {
        String requirement = StrUtil.trimToEmpty(req.getRequirement());
        String originalPrompt = StrUtil.trimToEmpty(req.getOriginalPrompt());
        String requestId = StrUtil.blankToDefault(StrUtil.trim(req.getRequestId()),
                UUID.randomUUID().toString());
        String idempotencyKey = "assist:" + StrUtil.maxLength(requestId, 150);

        // 幂等重放：已存在账本时直接返回历史结果/降级态，绝不再次调用付费模型
        AiGenerationCallDO existing = callService.findAssistCall(idempotencyKey);
        if (existing != null) {
            return resolveExistingCall(existing, requirement, originalPrompt);
        }

        Long callId = null;
        String rawResponse = null;
        try {
            AiModelDO model = resolveChatModel(req.getChatModelId());
            AiGenerationCallService.AssistCallStart start = callService.startAssistCall(idempotencyKey,
                    model.getPlatform(), model.getModel(), buildRequestSnapshot(req, model.getId()));
            AiGenerationCallDO call = start.call();
            callId = call.getId();
            if (!start.created()) {
                // 并发同 requestId：另一请求已抢占账本，本请求不得重复调用 Provider
                return resolveExistingCall(call, requirement, originalPrompt);
            }
            ChatModel chatModel = aiModelService.getChatModel(model.getId());
            rawResponse = callChat(chatModel, buildPrompt(requirement, req.getVisualRequirement(), originalPrompt));
            PromptAssistRespDTO result = parseSuggestion(rawResponse, requirement);
            Map<String, Object> output = buildOutputSnapshot(result);
            callService.markSucceeded(callId, "", rawResponse, output, null);
            result.setCallId(callId);
            result.setMessage(MESSAGE_SUCCESS);
            return result;
        } catch (Exception ex) {
            String error = AiGenerationResultService.sanitize(
                    ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage());
            if (callId != null) {
                try {
                    callService.markFailed(callId, rawResponse, error);
                } catch (Exception markEx) {
                    log.warn("[assistPrompt][账本失败态记录异常：{}]",
                            AiGenerationResultService.sanitize(markEx.getMessage()));
                }
            }
            log.warn("[assistPrompt][降级为原文：{}]", error);
            return buildDegraded(requirement, originalPrompt, callId);
        }
    }

    private AiModelDO resolveChatModel(Long chatModelId) {
        AiModelDO model;
        if (chatModelId != null) {
            model = aiModelService.validateModel(chatModelId);
            if (!AiModelTypeEnum.CHAT.getType().equals(model.getType())) {
                throw new IllegalArgumentException("指定模型不是对话模型");
            }
            return model;
        }
        model = aiModelService.getRequiredDefaultModel(AiModelTypeEnum.CHAT.getType());
        if (model == null) {
            throw new IllegalArgumentException("未配置默认对话模型");
        }
        if (!AiModelTypeEnum.CHAT.getType().equals(model.getType())) {
            throw new IllegalArgumentException("默认模型不是对话模型");
        }
        return model;
    }

    private Map<String, Object> buildRequestSnapshot(PromptAssistReqDTO req, Long modelId) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("requestId", req.getRequestId());
        snapshot.put("chatModelId", modelId);
        snapshot.put("requirement", req.getRequirement());
        snapshot.put("visualRequirement", req.getVisualRequirement());
        snapshot.put("originalPrompt", req.getOriginalPrompt());
        return snapshot;
    }

    private Prompt buildPrompt(String requirement, String visualRequirement, String originalPrompt) {
        StringBuilder user = new StringBuilder("中文需求：").append(requirement);
        if (StrUtil.isNotBlank(visualRequirement)) {
            user.append("\n视觉需求补充：").append(visualRequirement.trim());
        }
        if (StrUtil.isNotBlank(originalPrompt)) {
            user.append("\n运营当前人工提示词（仅供参考，不要自动覆盖人工已编辑内容）：").append(originalPrompt);
        }
        return new Prompt(List.of(new SystemMessage(SYSTEM_PROMPT), new UserMessage(user.toString())));
    }

    private String callChat(ChatModel chatModel, Prompt prompt) throws Exception {
        CompletableFuture<ChatResponse> future = CompletableFuture.supplyAsync(() -> chatModel.call(prompt));
        try {
            ChatResponse response = future.get(timeoutSeconds, TimeUnit.SECONDS);
            if (response == null || response.getResult() == null || response.getResult().getOutput() == null) {
                throw new IllegalStateException("对话模型返回为空");
            }
            return response.getResult().getOutput().getText();
        } catch (TimeoutException ex) {
            future.cancel(true);
            throw new IllegalStateException("提示词辅助扩写超时");
        } catch (ExecutionException ex) {
            Throwable cause = ex.getCause() == null ? ex : ex.getCause();
            throw new IllegalStateException(
                    cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage(), cause);
        } catch (InterruptedException ex) {
            future.cancel(true);
            Thread.currentThread().interrupt();
            throw new IllegalStateException("提示词辅助扩写被中断", ex);
        }
    }

    private PromptAssistRespDTO parseSuggestion(String rawResponse, String requirement) {
        String text = StrUtil.trimToEmpty(rawResponse);
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        if (start < 0 || end <= start) {
            throw new IllegalStateException("扩写结果不是合法 JSON");
        }
        JSONObject obj = JSONUtil.parseObj(text.substring(start, end + 1));
        PromptAssistRespDTO resp = new PromptAssistRespDTO();
        resp.setStatus(STATUS_SUCCEEDED);
        resp.setDegraded(false);
        resp.setSubject(getStr(obj, "subject", "主体"));
        resp.setColor(getStr(obj, "color", "颜色"));
        resp.setFabric(getStr(obj, "fabric", "面料"));
        resp.setScene(getStr(obj, "scene", "场景"));
        resp.setLight(getStr(obj, "light", "光线"));
        resp.setComposition(getStr(obj, "composition", "构图"));
        resp.setAction(getStr(obj, "action", "动作"));
        resp.setNegativePrompt(getStr(obj, "negativePrompt", "negative_prompt", "负面词"));
        String prompt = getStr(obj, "prompt", "提示词");
        if (StrUtil.isBlank(prompt)) {
            prompt = StrUtil.join("，", StrUtil.trim(resp.getSubject()), StrUtil.trim(resp.getColor()),
                    StrUtil.trim(resp.getFabric()), StrUtil.trim(resp.getScene()), StrUtil.trim(resp.getLight()),
                    StrUtil.trim(resp.getComposition()), StrUtil.trim(resp.getAction()));
        }
        if (StrUtil.isBlank(prompt)) {
            throw new IllegalStateException("扩写结果缺少提示词内容");
        }
        resp.setPrompt(prompt);
        resp.setRawRequirement(requirement);
        return resp;
    }

    private static String getStr(JSONObject obj, String... keys) {
        for (String key : keys) {
            Object value = obj.get(key);
            if (value != null && StrUtil.isNotBlank(String.valueOf(value))) {
                return String.valueOf(value).trim();
            }
        }
        return "";
    }

    private Map<String, Object> buildOutputSnapshot(PromptAssistRespDTO resp) {
        Map<String, Object> output = new LinkedHashMap<>();
        output.put("rawRequirement", resp.getRawRequirement());
        output.put("prompt", resp.getPrompt());
        output.put("negativePrompt", resp.getNegativePrompt());
        output.put("subject", resp.getSubject());
        output.put("color", resp.getColor());
        output.put("fabric", resp.getFabric());
        output.put("scene", resp.getScene());
        output.put("light", resp.getLight());
        output.put("composition", resp.getComposition());
        output.put("action", resp.getAction());
        return output;
    }

    private PromptAssistRespDTO resolveExistingCall(AiGenerationCallDO call, String requirement,
                                                    String originalPrompt) {
        if (AiGenerationCallDO.STATUS_SUCCEEDED.equals(call.getStatus())) {
            try {
                JSONObject output = JSONUtil.parseObj(StrUtil.trimToEmpty(call.getOutputSnapshot()));
                PromptAssistRespDTO cached = new PromptAssistRespDTO();
                cached.setStatus(STATUS_SUCCEEDED);
                cached.setDegraded(false);
                cached.setMessage(MESSAGE_SUCCESS);
                cached.setSubject(getStr(output, "subject"));
                cached.setColor(getStr(output, "color"));
                cached.setFabric(getStr(output, "fabric"));
                cached.setScene(getStr(output, "scene"));
                cached.setLight(getStr(output, "light"));
                cached.setComposition(getStr(output, "composition"));
                cached.setAction(getStr(output, "action"));
                cached.setNegativePrompt(getStr(output, "negativePrompt"));
                cached.setPrompt(getStr(output, "prompt"));
                cached.setRawRequirement(StrUtil.blankToDefault(getStr(output, "rawRequirement"), requirement));
                cached.setCallId(call.getId());
                if (StrUtil.isNotBlank(cached.getPrompt())) {
                    return cached;
                }
            } catch (RuntimeException ignored) {
                // 历史输出损坏时不再发起付费调用，返回降级提示
            }
            return buildDegraded(requirement, originalPrompt, call.getId(),
                    "历史扩写结果无法读取，请使用新的请求重新发起");
        }
        if (AiGenerationCallDO.STATUS_STARTED.equals(call.getStatus())) {
            return buildDegraded(requirement, originalPrompt, call.getId(),
                    "提示词扩写正在处理中，请稍后重试");
        }
        return buildDegraded(requirement, originalPrompt, call.getId(),
                "该请求已完成处理但不可用，请使用新的请求重新发起");
    }

    private PromptAssistRespDTO buildDegraded(String requirement, String originalPrompt, Long callId) {
        return buildDegraded(requirement, originalPrompt, callId, MESSAGE_DEGRADED);
    }

    private PromptAssistRespDTO buildDegraded(String requirement, String originalPrompt, Long callId,
                                              String message) {
        PromptAssistRespDTO resp = new PromptAssistRespDTO();
        resp.setStatus(STATUS_DEGRADED);
        resp.setDegraded(true);
        resp.setMessage(message);
        resp.setPrompt(StrUtil.isNotBlank(originalPrompt) ? originalPrompt : requirement);
        resp.setNegativePrompt("");
        resp.setSubject("");
        resp.setColor("");
        resp.setFabric("");
        resp.setScene("");
        resp.setLight("");
        resp.setComposition("");
        resp.setAction("");
        resp.setRawRequirement(requirement);
        resp.setCallId(callId);
        return resp;
    }

}
