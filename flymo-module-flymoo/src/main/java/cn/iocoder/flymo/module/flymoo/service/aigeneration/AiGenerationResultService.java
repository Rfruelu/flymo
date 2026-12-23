package cn.iocoder.flymo.module.flymoo.service.aigeneration;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationTaskDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationTaskMapper;

import java.util.List;
import java.util.regex.Pattern;

/**
 * AI 生成结果转存与回写 Service（详设 §7.4）
 *
 * <p>图片执行器与后续视频轮询（010）共用；依赖方向 Service → Executor → ResultService，不反向依赖。</p>
 */
public interface AiGenerationResultService {

    Pattern SECRET_TOKEN = Pattern.compile("sk-[A-Za-z0-9_-]{6,}");
    Pattern BEARER_TOKEN = Pattern.compile("(?i)Bearer\\s+[A-Za-z0-9._~+/=-]+");
    Pattern SECRET_PAIR = Pattern.compile(
            "(?i)\\b(api[_-]?key|access[_-]?key|secret[_-]?key|secret|ak|sk)\\b\\s*[=:]\\s*[^\\s\"',}&]+");

    /**
     * 结果 URL 转存为素材 + 回写节点输出，单事务；仅 RUNNING 才落库，迟到结果直接丢弃
     *
     * @param task       AI 生成任务
     * @param resultUrls 服务商返回的结果 URL（图片 24h 时效，必须立即转存）
     */
    void transferAndWriteBack(AiGenerationTaskDO task, List<String> resultUrls);

    /**
     * 置失败：仅 RUNNING 生效，失败原因脱敏 + 截断后入库
     */
    void markFailed(Long taskId, String errorMsg);

    /**
     * 置结果未知：付费调用可能已产生费用，禁止自动重试（仅 PENDING/RUNNING 生效）
     */
    void markOutcomeUnknown(Long taskId, String errorMsg);

    /**
     * 失败原因脱敏（不截断，用于快照/日志）
     */
    static String sanitizeUnbounded(String message) {
        if (StrUtil.isBlank(message)) {
            return "";
        }
        String sanitized = SECRET_TOKEN.matcher(message).replaceAll("sk-***");
        sanitized = BEARER_TOKEN.matcher(sanitized).replaceAll("Bearer ***");
        sanitized = SECRET_PAIR.matcher(sanitized).replaceAll("$1=***");
        return sanitized.trim();
    }

    /**
     * 失败原因脱敏：日志与 error_msg 都不得出现 API Key / AK / SK
     */
    static String sanitize(String message) {
        return AiGenerationTaskMapper.truncateErrorMsg(
                sanitizeUnbounded(message).replaceAll("\\s+", " "));
    }

}