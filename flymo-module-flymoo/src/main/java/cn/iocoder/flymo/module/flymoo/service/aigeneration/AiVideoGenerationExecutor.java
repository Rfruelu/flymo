package cn.iocoder.flymo.module.flymoo.service.aigeneration;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.flymo.framework.common.exception.ServiceException;
import cn.iocoder.flymo.framework.tenant.core.util.TenantUtils;
import cn.iocoder.flymo.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.flymo.module.ai.service.model.AiModelService;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationCallDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationPlanDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationTaskDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationPlanMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationTaskMapper;
import cn.iocoder.flymo.module.flymoo.enums.AiGenerationStatusEnum;
import cn.iocoder.flymo.module.flymoo.framework.config.FlymooProperties;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.adapter.GenerationContext;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.adapter.VideoGenerationAdapter;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.adapter.VideoGenerationAdapterRouter;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.adapter.VideoGenerationContextBuilder;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 视频生成提交执行器（详设 §5.8 / §7.3）。
 *
 * <p>提交前先落 VIDEO_SUBMIT 调用账本 STARTED；提交 POST 由适配器单次执行。2xx 拿到外部任务 id →
 * 账本 SUCCEEDED 并持久化 external_task_id；明确失败 → FAILED；网络/5xx/无外部 id 等无法确认是否
 * 已计费 → 任务与账本 OUTCOME_UNKNOWN，不自动重试。仅 external_task_id 非空的任务才进入 GET 轮询。</p>
 */
@Component
@Slf4j
public class AiVideoGenerationExecutor {

    /**
     * 线程池拒绝后的重投延迟；不置失败
     */
    private static final int REJECT_RETRY_DELAY_SECONDS = 30;

    @Resource
    private AiModelService aiModelService;

    @Resource
    private VideoGenerationAdapterRouter adapterRouter;

    @Resource
    private VideoGenerationContextBuilder contextBuilder;

    @Resource
    private AiGenerationResultService resultService;

    @Resource
    private AiGenerationTaskMapper taskMapper;

    @Resource
    private AiGenerationCallService callService;

    @Resource
    private AiGenerationPlanMapper planMapper;

    @Resource
    private FlymooProperties properties;

    @Resource(name = "flymooAiImageExecutor")
    private ThreadPoolTaskExecutor pool;

    /**
     * 抢占 PENDING→RUNNING 后投递；多节点/重复调用只有一个线程真正提交
     */
    public void dispatch(Long taskId) {
        if (!isPlanApproved(taskId)) {
            return;
        }
        if (!taskMapper.casStatus(taskId, AiGenerationStatusEnum.PENDING.getStatus(),
                AiGenerationStatusEnum.RUNNING.getStatus())) {
            return;
        }
        try {
            pool.execute(() -> run(taskId));
        } catch (TaskRejectedException ex) {
            log.warn("[dispatch][taskId({}) 线程池已满，回退 PENDING]", taskId);
            taskMapper.revertToPending(taskId, LocalDateTime.now().plusSeconds(REJECT_RETRY_DELAY_SECONDS));
        }
    }

    private boolean isPlanApproved(Long taskId) {
        AiGenerationTaskDO task = TenantUtils.executeIgnore(() -> taskMapper.selectById(taskId));
        if (task == null || task.getPlanId() == null) {
            return true;
        }
        AiGenerationPlanDO plan = planMapper == null ? null : planMapper.selectById(task.getPlanId());
        return plan != null && AiGenerationPlanDO.STATUS_APPROVED.equals(plan.getStatus());
    }

    private void run(Long taskId) {
        // 异步线程无租户上下文，读任务行必须忽略租户
        AiGenerationTaskDO task = TenantUtils.executeIgnore(() -> taskMapper.selectById(taskId));
        if (task == null) {
            return;
        }
        TenantUtils.execute(task.getTenantId(), () -> {
            AiGenerationPlanDO planRef = task.getPlanId() == null || planMapper == null
                    ? null : planMapper.selectById(task.getPlanId());
            if (task.getPlanId() != null
                    && (planRef == null || !AiGenerationPlanDO.STATUS_APPROVED.equals(planRef.getStatus()))) {
                log.warn("[run][taskId({}) 所属计划({}) 未审批，拒绝执行]", taskId, task.getPlanId());
                resultService.markFailed(taskId, "生成计划未审批");
                return;
            }
            runInTenant(taskId, task);
        });
    }

    private void runInTenant(Long taskId, AiGenerationTaskDO task) {
        AiModelDO model;
        VideoGenerationAdapter adapter;
        GenerationContext ctx;
        try {
            model = aiModelService.getModel(task.getModelId());
            adapter = adapterRouter.get(model.getPlatform());
            ctx = contextBuilder.build(task);
        } catch (Exception ex) {
            log.warn("[run][taskId({}) 视频提交前置校验失败：{}]", taskId,
                    AiGenerationResultService.sanitize(ex.getMessage()));
            resultService.markFailed(taskId, ex.getMessage());
            return;
        }

        int attemptNo = (task.getRetryCount() == null ? 0 : task.getRetryCount()) + 1;
        AiGenerationCallDO call = callService.startCall(task, AiGenerationCallDO.TYPE_VIDEO_SUBMIT, 0,
                "task:" + taskId + ":video:" + attemptNo + ":0",
                model.getPlatform(), model.getModel(), "", buildSnapshot(ctx, model));
        VideoGenerationAdapter.SubmitResult result;
        try {
            result = adapter.submit(ctx);
        } catch (Exception ex) {
            log.warn("[run][taskId({}) 视频提交异常：{}]", taskId,
                    AiGenerationResultService.sanitize(ex.getMessage()));
            if (ex instanceof ServiceException se && se.isOutcomeUnknown()) {
                callService.markOutcomeUnknown(call.getId(), null, ex.getMessage());
                resultService.markOutcomeUnknown(taskId, ex.getMessage());
            } else {
                callService.markFailed(call.getId(), null, ex.getMessage());
                resultService.markFailed(taskId, ex.getMessage());
            }
            return;
        }

        if (StrUtil.isBlank(result.externalTaskId())) {
            String msg = "视频提交未返回外部任务 id";
            callService.markOutcomeUnknown(call.getId(), null, msg);
            resultService.markOutcomeUnknown(taskId, msg);
            return;
        }
        if (result.immediatelyDone()) {
            callService.markSucceeded(call.getId(), result.externalTaskId(),
                    Map.of("externalTaskId", result.externalTaskId(), "immediatelyDone", true),
                    Map.of("result_urls", result.resultUrls()), result.resultUrls());
            try {
                resultService.transferAndWriteBack(task, result.resultUrls());
            } catch (Exception ex) {
                log.warn("[run][taskId({}) 视频转存失败：{}]", taskId,
                        AiGenerationResultService.sanitize(ex.getMessage()));
                resultService.markFailed(taskId, ex.getMessage());
            }
            return;
        }
        callService.markSucceeded(call.getId(), result.externalTaskId(),
                Map.of("externalTaskId", result.externalTaskId()), Map.of(), List.of());
        LocalDateTime next = VideoPollBackoff.nextPollTime(task.getCreateTime(), LocalDateTime.now(),
                properties.getAi().getPollVideoSeconds());
        taskMapper.updateSubmitted(taskId, result.externalTaskId(), next);
    }

    private Map<String, Object> buildSnapshot(GenerationContext ctx, AiModelDO model) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("provider", model == null ? "" : model.getPlatform());
        snapshot.put("model", ctx.getModel());
        snapshot.put("baseUrl", ctx.getBaseUrl());
        snapshot.put("prompt", ctx.getPromptSnapshot());
        if (ctx.getParams() != null) {
            Map<String, Object> params = new LinkedHashMap<>();
            if (!StrUtil.startWith(ctx.getModel(), "wan2.7-i2v")) {
                params.put("ratio", ctx.getParams().getRatio());
            }
            params.put("durationSeconds", ctx.getParams().getDurationSeconds());
            if (!StrUtil.startWith(ctx.getModel(), "wan2.7-")) {
                params.put("audioEnabled", ctx.getParams().getAudioEnabled());
            }
            if (StrUtil.isNotBlank(ctx.getParams().getNegativePrompt())) {
                params.put("negativePrompt", ctx.getParams().getNegativePrompt());
            }
            if (ctx.getParams().getSeed() != null) {
                params.put("seed", ctx.getParams().getSeed());
            }
            snapshot.put("params", params);
        }
        List<GenerationContext.RefMedia> medias = ctx.getRefMedias();
        List<String> refUrls = medias == null ? List.of()
                : medias.stream().map(GenerationContext.RefMedia::url).toList();
        snapshot.put("refImageUrls", refUrls);
        snapshot.put("refImages", buildRefImages(medias));
        return snapshot;
    }

    private List<Map<String, Object>> buildRefImages(List<GenerationContext.RefMedia> medias) {
        if (medias == null || medias.isEmpty()) {
            return List.of();
        }
        List<Map<String, Object>> refImages = new ArrayList<>(medias.size());
        for (int i = 0; i < medias.size(); i++) {
            GenerationContext.RefMedia media = medias.get(i);
            Map<String, Object> ref = new LinkedHashMap<>();
            ref.put("order", i);
            ref.put("role", media.role());
            ref.put("url", media.url());
            refImages.add(ref);
        }
        return refImages;
    }

}
