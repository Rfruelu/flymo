package cn.iocoder.flymo.module.flymoo.service.aigeneration;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationCallDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationTaskDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationCallMapper;
import jakarta.annotation.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;

/**
 * AI 付费调用账本 Service 实现：快照入库前统一脱敏且不截断密钥。
 */
@Service
public class AiGenerationCallServiceImpl implements AiGenerationCallService {

    private static final int SNAPSHOT_MAX_LENGTH = 60000;

    @Resource
    private AiGenerationCallMapper callMapper;

    @Override
    public AiGenerationCallDO startCall(AiGenerationTaskDO task, String callType, int itemIndex,
                                        String idempotencyKey, String providerPlatform, String providerModel,
                                        String sourceUrl, Object requestSnapshot) {
        AiGenerationCallDO existing = callMapper.selectByIdempotencyKey(idempotencyKey);
        if (existing != null) {
            return existing;
        }
        int attemptNo = (task.getRetryCount() == null ? 0 : task.getRetryCount()) + 1;
        AiGenerationCallDO call = AiGenerationCallDO.builder()
                .taskId(task.getId())
                .planId(task.getPlanId())
                .planItemId(task.getPlanItemId())
                .attemptNo(attemptNo)
                .callType(callType)
                .itemIndex(itemIndex)
                .idempotencyKey(idempotencyKey)
                .requestFingerprint(StrUtil.nullToEmpty(task.getRequestFingerprint()))
                .status(AiGenerationCallDO.STATUS_STARTED)
                .externalTaskId("")
                .providerPlatform(StrUtil.nullToEmpty(providerPlatform))
                .providerModel(StrUtil.nullToEmpty(providerModel))
                .sourceUrl(StrUtil.nullToEmpty(sourceUrl))
                .requestSnapshot(toSnapshot(requestSnapshot))
                .responseSnapshot("")
                .outputSnapshot("")
                .errorMsg("")
                .build();
        try {
            callMapper.insert(call);
            return call;
        } catch (DuplicateKeyException ex) {
            AiGenerationCallDO raced = callMapper.selectByIdempotencyKey(idempotencyKey);
            if (raced == null) {
                throw ex;
            }
            return raced;
        }
    }

    @Override
    public AiGenerationCallDO findAssistCall(String idempotencyKey) {
        return callMapper.selectByIdempotencyKey(idempotencyKey);
    }

    @Override
    public AssistCallStart startAssistCall(String idempotencyKey, String providerPlatform, String providerModel,
                                           Object requestSnapshot) {
        AiGenerationCallDO existing = callMapper.selectByIdempotencyKey(idempotencyKey);
        if (existing != null) {
            return new AssistCallStart(existing, false);
        }
        AiGenerationCallDO call = AiGenerationCallDO.builder()
                .taskId(null)
                .attemptNo(1)
                .callType(AiGenerationCallDO.TYPE_PROMPT_ASSIST)
                .itemIndex(0)
                .idempotencyKey(idempotencyKey)
                .requestFingerprint("")
                .status(AiGenerationCallDO.STATUS_STARTED)
                .externalTaskId("")
                .providerPlatform(StrUtil.nullToEmpty(providerPlatform))
                .providerModel(StrUtil.nullToEmpty(providerModel))
                .sourceUrl("")
                .requestSnapshot(toSnapshot(requestSnapshot))
                .responseSnapshot("")
                .outputSnapshot("")
                .errorMsg("")
                .build();
        try {
            callMapper.insert(call);
            return new AssistCallStart(call, true);
        } catch (DuplicateKeyException ex) {
            AiGenerationCallDO raced = callMapper.selectByIdempotencyKey(idempotencyKey);
            if (raced == null) {
                throw ex;
            }
            return new AssistCallStart(raced, false);
        }
    }

    @Override
    public void markSucceeded(Long callId, String externalTaskId, Object responseSnapshot, Object outputSnapshot,
                              List<String> resultUrls) {
        callMapper.updateStatus(callId, AiGenerationCallDO.STATUS_STARTED, AiGenerationCallDO.STATUS_SUCCEEDED,
                StrUtil.nullToEmpty(externalTaskId), toSnapshot(responseSnapshot), toSnapshot(outputSnapshot),
                resultUrls, "");
    }

    @Override
    public void markFailed(Long callId, Object responseSnapshot, String errorMsg) {
        callMapper.updateStatus(callId, AiGenerationCallDO.STATUS_STARTED, AiGenerationCallDO.STATUS_FAILED,
                "", toSnapshot(responseSnapshot), "", null,
                AiGenerationResultService.sanitize(errorMsg));
    }

    @Override
    public void markOutcomeUnknown(Long callId, Object responseSnapshot, String errorMsg) {
        callMapper.updateStatus(callId, AiGenerationCallDO.STATUS_STARTED,
                AiGenerationCallDO.STATUS_OUTCOME_UNKNOWN, "", toSnapshot(responseSnapshot), "", null,
                AiGenerationResultService.sanitize(errorMsg));
    }

    @Override
    public List<AiGenerationCallDO> listByTaskId(Long taskId) {
        return callMapper.selectListByTaskId(taskId);
    }

    @Override
    public List<AiGenerationCallDO> listByPlanId(Long planId) {
        return callMapper.selectListByPlanId(planId);
    }

    @Override
    public List<String> findReusableImageUrls(Long taskId) {
        return findReusableUrls(taskId, AiGenerationCallDO.TYPE_IMAGE_GENERATION);
    }

    @Override
    public List<String> findReusableImageEditUrls(Long taskId) {
        return findReusableUrls(taskId, AiGenerationCallDO.TYPE_IMAGE_EDIT);
    }

    private List<String> findReusableUrls(Long taskId, String callType) {
        List<AiGenerationCallDO> calls = callMapper.selectListByTaskAndTypeAndStatus(taskId,
                callType, AiGenerationCallDO.STATUS_SUCCEEDED);
        for (int i = calls.size() - 1; i >= 0; i--) {
            AiGenerationCallDO call = calls.get(i);
            if (CollUtil.isNotEmpty(call.getResultUrls())) {
                return call.getResultUrls();
            }
        }
        return null;
    }

    @Override
    public String findReusableUpscaleUrl(Long taskId, String sourceUrl) {
        List<AiGenerationCallDO> calls = callMapper.selectListByTaskAndTypeAndStatus(taskId,
                AiGenerationCallDO.TYPE_UPSCALE, AiGenerationCallDO.STATUS_SUCCEEDED);
        for (int i = calls.size() - 1; i >= 0; i--) {
            AiGenerationCallDO call = calls.get(i);
            if (Objects.equals(call.getSourceUrl(), sourceUrl) && CollUtil.isNotEmpty(call.getResultUrls())) {
                return call.getResultUrls().get(0);
            }
        }
        return null;
    }

    @Override
    public int markStartedOutcomeUnknownForUnknownTasks(String errorMsg) {
        return callMapper.markStartedOutcomeUnknownForUnknownTasks(
                AiGenerationResultService.sanitize(errorMsg));
    }

    public static String toSnapshot(Object value) {
        if (value == null) {
            return "";
        }
        String text;
        if (value instanceof String str) {
            text = str;
        } else {
            try {
                text = JSONUtil.toJsonStr(value);
            } catch (RuntimeException ex) {
                text = String.valueOf(value);
            }
        }
        String sanitized = AiGenerationResultService.sanitizeUnbounded(text);
        return StrUtil.sub(sanitized, 0, SNAPSHOT_MAX_LENGTH);
    }

}
