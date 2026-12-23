package cn.iocoder.flymo.module.flymoo.service.aigeneration;

import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationCallDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationTaskDO;

import java.util.List;

/**
 * AI 付费调用账本 Service：调用前 STARTED、成功后 SUCCEEDED、明确失败 FAILED、结果不确定 OUTCOME_UNKNOWN。
 */
public interface AiGenerationCallService {

    /**
     * 记录一次付费调用开始（幂等键已存在则返回原记录）
     */
    AiGenerationCallDO startCall(AiGenerationTaskDO task, String callType, int itemIndex, String idempotencyKey,
                                 String providerPlatform, String providerModel, String sourceUrl,
                                 Object requestSnapshot);

    /**
     * 查找提示词辅助扩写幂等账本；不存在返回 null
     */
    AiGenerationCallDO findAssistCall(String idempotencyKey);

    /**
     * 记录一次非生成任务的付费调用（如提示词辅助扩写）：taskId 为空。
     * created=false 表示幂等键已存在，调用方不得再次发起付费调用。
     */
    AssistCallStart startAssistCall(String idempotencyKey, String providerPlatform, String providerModel,
                                    Object requestSnapshot);

    void markSucceeded(Long callId, String externalTaskId, Object responseSnapshot, Object outputSnapshot,
                       List<String> resultUrls);

    void markFailed(Long callId, Object responseSnapshot, String errorMsg);

    void markOutcomeUnknown(Long callId, Object responseSnapshot, String errorMsg);

    List<AiGenerationCallDO> listByTaskId(Long taskId);

    List<AiGenerationCallDO> listByPlanId(Long planId);

    /**
     * 复用该任务已成功的底图生成调用结果 URL；无则返回 null
     */
    List<String> findReusableImageUrls(Long taskId);

    /**
     * 复用该任务已成功的图像编辑调用结果 URL；无则返回 null
     */
    List<String> findReusableImageEditUrls(Long taskId);

    /**
     * 复用该任务已成功的指定源图超分结果 URL；无则返回 null
     */
    String findReusableUpscaleUrl(Long taskId, String sourceUrl);

    /**
     * 任务已被收敛为 OUTCOME_UNKNOWN 时，把仍为 STARTED 的账本同步标记为结果未知
     */
    int markStartedOutcomeUnknownForUnknownTasks(String errorMsg);

    record AssistCallStart(AiGenerationCallDO call, boolean created) {
    }

}
