package cn.iocoder.flymo.module.flymoo.service.aigeneration;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.flymo.framework.common.exception.ServiceException;
import cn.iocoder.flymo.framework.tenant.core.util.TenantUtils;
import cn.iocoder.flymo.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.flymo.module.ai.service.model.AiModelService;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenParamsDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationCallDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationPlanDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationTaskDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.material.MaterialDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationPlanMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationTaskMapper;
import cn.iocoder.flymo.module.flymoo.enums.AiGenerationStatusEnum;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.capability.ModelCapabilityMatrix;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.imageedit.BailianImageEditClient;
import cn.iocoder.flymo.module.flymoo.service.material.MaterialService;
import com.alibaba.cloud.ai.dashscope.image.DashScopeImageOptions;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.image.ImageModel;
import org.springframework.ai.image.ImageOptions;
import org.springframework.ai.image.ImagePrompt;
import org.springframework.ai.image.ImageResponse;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 图片生成执行器（详设 §5.8）
 *
 * <p>{@code ImageModel.call} 阻塞 5~20s，必须出 HTTP 线程；依赖方向
 * AiGenerationServiceImpl → 本类 → AiGenerationResultService，不反依赖 Service。</p>
 *
 * <p>付费调用保护：调用前先落调用账本 STARTED；Provider 返回后落 SUCCEEDED/FAILED；
 * 调用阶段异常或返回空结果无法确认计费结果 → 任务与账本都落 OUTCOME_UNKNOWN，禁止自动重试；
 * 重试时优先复用该任务已成功的底图调用结果，不重复生图。</p>
 */
@Component
@Slf4j
public class AiImageGenerationExecutor {

    /**
     * 线程池拒绝后的重投延迟；交恢复扫描兜底，不置失败
     */
    private static final int REJECT_RETRY_DELAY_SECONDS = 30;

    @Resource
    private AiModelService aiModelService;

    @Resource
    private AiGenerationResultService resultService;

    @Resource
    private AiGenerationTaskMapper taskMapper;

    @Resource
    private AiGenerationCallService callService;

    @Resource
    private AiGenerationPlanMapper planMapper;

    @Resource
    private MaterialService materialService;

    @Resource(name = "flymooAiImageExecutor")
    private ThreadPoolTaskExecutor pool;

    @Resource
    private AiImageSizeCalculator sizeCalculator;

    @Resource
    private ImageUpscaler imageUpscaler;

    @Resource
    private ModelCapabilityMatrix capabilityMatrix;

    @Resource
    private BailianImageEditClient imageEditClient;

    /**
     * 抢占 PENDING→RUNNING 后投递；多节点/重复调用只有一个线程真正执行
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
            log.warn("[dispatch][taskId({}) 线程池已满，回退 PENDING 待恢复扫描重投]", taskId);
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
        // 异步线程无租户上下文，读任务行必须忽略租户，否则 getRequiredTenantId 抛 NPE
        AiGenerationTaskDO task = TenantUtils.executeIgnore(() -> taskMapper.selectById(taskId));
        if (task == null) {
            return;
        }
        // 兜底二次校验：未审批计划的任务绝不允许发起付费调用（覆盖审批前被手工投递的窗口）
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
        ImageModel imageModel = null;
        AiImageSizeCalculator.Plan sizePlan = null;
        boolean imageEdit;
        try {
            model = aiModelService.getModel(task.getModelId());
            imageEdit = capabilityMatrix.resolveImageEdit(model == null ? null : model.getModel()) != null;
            if (!imageEdit) {
                imageModel = aiModelService.getImageModel(task.getModelId());
                sizePlan = sizeCalculator.calculate(task.getParams());
            }
        } catch (Exception ex) {
            log.warn("[run][taskId({}) 生成前置校验失败：{}]", taskId,
                    AiGenerationResultService.sanitize(ex.getMessage()));
            resultService.markFailed(taskId, ex.getMessage());
            return;
        }
        if (imageEdit) {
            runImageEdit(taskId, task, model);
            return;
        }

        List<String> urls = callService.findReusableImageUrls(taskId);
        if (urls == null) {
            int attemptNo = (task.getRetryCount() == null ? 0 : task.getRetryCount()) + 1;
            AiGenerationCallDO call = callService.startCall(task, AiGenerationCallDO.TYPE_IMAGE_GENERATION, 0,
                    "task:" + taskId + ":img:" + attemptNo + ":0",
                    model.getPlatform(), model.getModel(), "", buildRequestSnapshot(model, sizePlan, task));
            ImageResponse response;
            try {
                AiGenParamsDTO params = task.getParams();
                DashScopeImageOptions.Builder optionsBuilder = DashScopeImageOptions.builder()
                        .model(model.getModel())
                        .n(params.getCount())
                        .width(sizePlan.width())
                        .height(sizePlan.height());
                if (StrUtil.isNotBlank(params.getNegativePrompt())) {
                    optionsBuilder.negativePrompt(params.getNegativePrompt());
                }
                if (params.getSeed() != null) {
                    optionsBuilder.seed(params.getSeed());
                }
                ImageOptions options = optionsBuilder.build();
                response = imageModel.call(new ImagePrompt(task.getPromptSnapshot(), options));
            } catch (Exception ex) {
                log.warn("[run][taskId({}) 生图结果未知：{}]", taskId,
                        AiGenerationResultService.sanitize(ex.getMessage()));
                callService.markOutcomeUnknown(call.getId(), null, ex.getMessage());
                resultService.markOutcomeUnknown(taskId, ex.getMessage());
                return;
            }
            urls = extractUrls(response);
            if (CollUtil.isEmpty(urls)) {
                String msg = "AI 生图未返回结果 URL";
                callService.markOutcomeUnknown(call.getId(), buildResponseSnapshot(response), msg);
                resultService.markOutcomeUnknown(taskId, msg);
                return;
            }
            callService.markSucceeded(call.getId(), "", buildResponseSnapshot(response),
                    Map.of("result_urls", urls), urls);
        }

        try {
            // 009：4K 等超分档位先 upscale 再转存；factor=1 原样返回（零远端调用）。
            urls = imageUpscaler.upscale(task, urls, sizePlan.upscaleFactor());
            resultService.transferAndWriteBack(task, urls);
        } catch (Exception ex) {
            log.warn("[run][taskId({}) 生成失败：{}]", taskId,
                    AiGenerationResultService.sanitize(ex.getMessage()));
            if (ex instanceof ServiceException se && se.isOutcomeUnknown()) {
                resultService.markOutcomeUnknown(taskId, ex.getMessage());
            } else {
                resultService.markFailed(taskId, ex.getMessage());
            }
        }
    }

    /**
     * IMAGE_EDIT 路由（wanx2.1-imageedit）：提交 + 轮询由 {@link BailianImageEditClient} 完成，
     * 结果不经超分直接转存；账本 STARTED/SUCCEEDED/FAILED/OUTCOME_UNKNOWN 语义与文生图一致。
     */
    private void runImageEdit(Long taskId, AiGenerationTaskDO task, AiModelDO model) {
        List<String> urls = callService.findReusableImageEditUrls(taskId);
        if (urls == null) {
            int attemptNo = (task.getRetryCount() == null ? 0 : task.getRetryCount()) + 1;
            AiGenerationCallDO call = callService.startCall(task, AiGenerationCallDO.TYPE_IMAGE_EDIT, 0,
                    "task:" + taskId + ":edit:" + attemptNo + ":0",
                    model.getPlatform(), model.getModel(), "",
                    imageEditClient.requestSnapshot(task, model.getModel()));
            try {
                urls = imageEditClient.edit(task, model.getModel());
            } catch (Exception ex) {
                String msg = AiGenerationResultService.sanitize(ex.getMessage());
                log.warn("[run][taskId({}) 图像编辑失败：{}]", taskId, msg);
                boolean unknown = !(ex instanceof ServiceException se) || se.isOutcomeUnknown();
                if (unknown) {
                    callService.markOutcomeUnknown(call.getId(), null, msg);
                    resultService.markOutcomeUnknown(taskId, msg);
                } else {
                    callService.markFailed(call.getId(), null, msg);
                    resultService.markFailed(taskId, msg);
                }
                return;
            }
            if (CollUtil.isEmpty(urls)) {
                String msg = "AI 图像编辑未返回结果 URL";
                callService.markOutcomeUnknown(call.getId(), null, msg);
                resultService.markOutcomeUnknown(taskId, msg);
                return;
            }
            callService.markSucceeded(call.getId(), "", Map.of("resultUrls", urls),
                    Map.of("result_urls", urls), urls);
        }
        try {
            resultService.transferAndWriteBack(task, urls);
        } catch (Exception ex) {
            log.warn("[run][taskId({}) 编辑结果转存失败：{}]", taskId,
                    AiGenerationResultService.sanitize(ex.getMessage()));
            resultService.markFailed(taskId, ex.getMessage());
        }
    }

    private Map<String, Object> buildRequestSnapshot(AiModelDO model, AiImageSizeCalculator.Plan plan,
                                                     AiGenerationTaskDO task) {
        AiGenParamsDTO params = task.getParams();
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("provider", model.getPlatform());
        snapshot.put("model", model.getModel());
        snapshot.put("sizeTier", params.getSizeTier());
        snapshot.put("ratio", params.getRatio());
        snapshot.put("count", params.getCount());
        snapshot.put("width", plan.width());
        snapshot.put("height", plan.height());
        snapshot.put("upscaleFactor", plan.upscaleFactor());
        if (StrUtil.isNotBlank(params.getNegativePrompt())) {
            snapshot.put("negativePrompt", params.getNegativePrompt());
        }
        if (params.getSeed() != null) {
            snapshot.put("seed", params.getSeed());
        }
        snapshot.put("refMaterialIds", task.getRefMaterialIds());
        snapshot.put("refImages", buildRefImages(task.getRefMaterialIds()));
        snapshot.put("prompt", task.getPromptSnapshot());
        return snapshot;
    }

    /**
     * 参考素材按入参顺序固化为 URL + 角色，供 025 快照追溯；解析失败不阻断生图，保留 ID 占位。
     */
    private List<Map<String, Object>> buildRefImages(List<Long> refMaterialIds) {
        if (CollUtil.isEmpty(refMaterialIds)) {
            return List.of();
        }
        Map<Long, String> urlById = Map.of();
        try {
            List<MaterialDO> materials = materialService.getMaterialList(refMaterialIds);
            if (materials != null) {
                urlById = materials.stream()
                        .filter(material -> material.getId() != null && StrUtil.isNotBlank(material.getFileUrl()))
                        .collect(Collectors.toMap(MaterialDO::getId, MaterialDO::getFileUrl, (a, b) -> a));
            }
        } catch (RuntimeException ex) {
            log.warn("[buildRequestSnapshot][解析参考素材 URL 失败：{}]",
                    AiGenerationResultService.sanitize(ex.getMessage()));
        }
        List<Map<String, Object>> refImages = new ArrayList<>(refMaterialIds.size());
        for (int i = 0; i < refMaterialIds.size(); i++) {
            Long materialId = refMaterialIds.get(i);
            Map<String, Object> ref = new LinkedHashMap<>();
            ref.put("order", i);
            ref.put("role", "reference");
            ref.put("materialId", materialId);
            ref.put("url", urlById.getOrDefault(materialId, ""));
            refImages.add(ref);
        }
        return refImages;
    }

    private Map<String, Object> buildResponseSnapshot(ImageResponse response) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("resultUrls", extractUrls(response));
        return snapshot;
    }

    private List<String> extractUrls(ImageResponse response) {
        if (response == null || CollUtil.isEmpty(response.getResults())) {
            return List.of();
        }
        return response.getResults().stream()
                .filter(generation -> generation.getOutput() != null)
                .map(generation -> generation.getOutput().getUrl())
                .filter(StrUtil::isNotBlank)
                .toList();
    }

}
