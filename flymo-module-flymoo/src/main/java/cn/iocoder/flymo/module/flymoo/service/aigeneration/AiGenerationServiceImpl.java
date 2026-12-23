package cn.iocoder.flymo.module.flymoo.service.aigeneration;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.flymo.framework.common.enums.CommonStatusEnum;
import cn.iocoder.flymo.framework.common.util.object.BeanUtils;
import cn.iocoder.flymo.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.flymo.framework.tenant.core.util.TenantUtils;
import cn.iocoder.flymo.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.flymo.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.flymo.module.ai.service.model.AiModelService;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenParamsDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationCallRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationCapabilityRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationCreateReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationRetryReqDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationTaskDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.material.MaterialDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.process.LaunchProcessDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.prompt.PromptDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationTaskMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.process.LaunchProcessMapper;
import cn.iocoder.flymo.module.flymoo.enums.AiGenTypeEnum;
import cn.iocoder.flymo.module.flymoo.enums.AiGenerationStatusEnum;
import cn.iocoder.flymo.module.flymoo.framework.config.FlymooProperties;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.adapter.GenerationContext;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.adapter.VideoGenerationAdapter;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.adapter.VideoGenerationAdapterRouter;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.adapter.VideoGenerationContextBuilder;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.capability.ModelCapability;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.capability.ModelCapabilityMatrix;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.capability.ModelCapabilityValidator;
import cn.iocoder.flymo.module.flymoo.service.material.MaterialService;
import cn.iocoder.flymo.module.flymoo.service.prompt.PromptService;
import cn.iocoder.flymo.module.flymoo.service.prompt.PromptTemplateRenderer;
import cn.iocoder.flymo.module.flymoo.service.task.LaunchRequirementService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static cn.iocoder.flymo.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_GENERATION_TIMEOUT;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_MODEL_NOT_EXISTS;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_PARAM_UNSUPPORTED;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_RETRY_CONFIRM_REQUIRED;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_TASK_NOT_EXISTS;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_TASK_STATUS_INVALID;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.LAUNCH_PROCESS_NOT_EXISTS;

/**
 * AI 生成任务 Service 实现类（详设 §2.6 / §5.8 / §7.2 / §7.5）
 */
@Service
@Validated
@Slf4j
public class AiGenerationServiceImpl implements AiGenerationService {

    /**
     * 单轮恢复扫描上限；未扫到的下一轮继续，避免长时间占用 job 锁
     */
    private static final int IMAGE_RECOVER_LIMIT = 20;
    /**
     * 单轮视频轮询扫描上限（详设 §7.2）
     */
    private static final int VIDEO_POLL_LIMIT = 50;
    /**
     * 单任务轮询锁前缀：手动刷新与 job 互斥（详设 §7.5）
     */
    private static final String POLL_LOCK_PREFIX = "flymoo:ai:poll:";

    @Resource
    private AiGenerationTaskMapper taskMapper;

    @Resource
    private LaunchProcessMapper processMapper;

    @Resource
    private AiModelService aiModelService;

    @Resource
    private PromptService promptService;

    @Resource
    private LaunchRequirementService requirementService;

    @Resource
    private AiImageGenerationExecutor imageExecutor;

    @Resource
    private AiVideoGenerationExecutor videoExecutor;

    @Resource
    private VideoGenerationAdapterRouter adapterRouter;

    @Resource
    private VideoGenerationContextBuilder contextBuilder;

    @Resource
    private AiGenerationResultService resultService;

    @Resource
    private AiGenerationCallService callService;

    @Resource
    private AiImageSizeCalculator sizeCalculator;

    @Resource
    private ModelCapabilityMatrix capabilityMatrix;

    @Resource
    private ModelCapabilityValidator capabilityValidator;

    @Resource
    private FlymooProperties properties;

    @Resource
    private MaterialService materialService;

    @Resource
    private RedissonClient redissonClient;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createTask(AiGenerationCreateReqDTO req) {
        return createTaskInternal(req, null, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createPlanTask(AiGenerationCreateReqDTO req, Long planId, Long planItemId,
                               AiPromptSnapshot promptSnapshot) {
        return createTaskInternal(req, planId, planItemId, promptSnapshot);
    }

    @Override
    public AiPromptSnapshot prepareCreateRequest(AiGenerationCreateReqDTO req) {
        return validateAndPrepare(req);
    }

    private AiPromptSnapshot validateAndPrepare(AiGenerationCreateReqDTO req) {
        AiGenTypeEnum genType = validateGenType(req.getGenType());
        AiModelDO model = validateModel(req.getModelId(), genType);
        AiGenParamsDTO params = req.getParams() == null ? new AiGenParamsDTO() : req.getParams();
        req.setParams(params);
        int refCount = req.getRefMaterialIds() == null ? 0 : req.getRefMaterialIds().size();
        List<String> refRoles = resolveRefRoles(genType, params, refCount);
        ModelCapability capability = resolveCapability(genType, model, refCount, refRoles);
        if (capability.kind() == ModelCapability.Kind.IMAGE_EDIT) {
            // 配置为超分用的模型记录只服务系统超分，不得作为用户生成/编辑模型
            validateNotUpscaleModel(req.getModelId());
            fillImageEditInputs(params, req.getRefMaterialIds());
        }
        AiPromptSnapshot promptSnapshot = buildPromptSnapshot(req);
        // 030/035：能力矩阵前置校验（未声明字段/取值/必填/互斥/时长比例/提示词长度/参考素材角色）
        capabilityValidator.validate(capability, params.collectProvidedValues(), promptSnapshot.getPromptSnapshot(),
                genType == AiGenTypeEnum.VIDEO ? refRoles : List.of());
        if (genType == AiGenTypeEnum.VIDEO || capability.kind() == ModelCapability.Kind.IMAGE_EDIT) {
            // 视频/编辑无尺寸档位概念；矩阵已校验全部字段与角色
        } else {
            params.normalizeCount(params.getCount() == null ? 1 : params.getCount());
            // 提前算一次尺寸：不支持的档位/比例在落库前拒绝，不产生任务行
            sizeCalculator.calculate(params);
            // 009：超分可用性/倍数校验 + 超分模型隔离，失败即拒不落库
            validateUpscale(params, req.getModelId());
        }
        return promptSnapshot;
    }

    private List<String> resolveRefRoles(AiGenTypeEnum genType, AiGenParamsDTO params, int refCount) {
        if (genType != AiGenTypeEnum.VIDEO) {
            // 图片：T2I 参考素材仅入快照；IMAGE_EDIT 由 fillImageEditInputs 落为 base/mask 字段
            return List.of();
        }
        List<String> explicit = params.getRefRoles();
        if (explicit != null) {
            if (explicit.size() != refCount) {
                throw exception(AI_PARAM_UNSUPPORTED);
            }
            for (String role : explicit) {
                if (StrUtil.isBlank(role)) {
                    throw exception(AI_PARAM_UNSUPPORTED);
                }
            }
            return new ArrayList<>(explicit);
        }
        if (refCount > 2) {
            // 多参考素材必须显式声明角色（refRoles），否则无法确定上游角色语义
            throw exception(AI_PARAM_UNSUPPORTED);
        }
        if (refCount == 0) {
            return List.of();
        }
        return refCount == 1 ? List.of("first_frame") : List.of("first_frame", "last_frame");
    }

    /**
     * IMAGE_EDIT 参考素材映射：首个素材=原图 baseImageUrl；description_edit_with_mask 时次个=蒙版 maskImageUrl。
     * 显式传入的 baseImageUrl/maskImageUrl 优先，不覆盖。
     */
    private void fillImageEditInputs(AiGenParamsDTO params, List<Long> refMaterialIds) {
        if (StrUtil.isNotBlank(params.getBaseImageUrl())
                && (!requiresMask(params) || StrUtil.isNotBlank(params.getMaskImageUrl()))) {
            return;
        }
        List<String> urls = resolveMaterialUrls(refMaterialIds);
        if (StrUtil.isBlank(params.getBaseImageUrl()) && !urls.isEmpty()) {
            params.setBaseImageUrl(urls.get(0));
        }
        if (requiresMask(params) && StrUtil.isBlank(params.getMaskImageUrl()) && urls.size() > 1) {
            params.setMaskImageUrl(urls.get(1));
        }
    }

    private boolean requiresMask(AiGenParamsDTO params) {
        return "description_edit_with_mask".equals(params.getFunction());
    }

    private List<String> resolveMaterialUrls(List<Long> refMaterialIds) {
        if (refMaterialIds == null || refMaterialIds.isEmpty()) {
            return List.of();
        }
        Map<Long, String> urlById = materialService.getMaterialList(refMaterialIds).stream()
                .filter(material -> material.getId() != null && StrUtil.isNotBlank(material.getFileUrl()))
                .collect(Collectors.toMap(MaterialDO::getId, MaterialDO::getFileUrl, (a, b) -> a));
        List<String> urls = new ArrayList<>();
        for (Long id : refMaterialIds) {
            String url = urlById.get(id);
            if (StrUtil.isNotBlank(url)) {
                urls.add(url);
            }
        }
        return urls;
    }

    private ModelCapability resolveCapability(AiGenTypeEnum genType, AiModelDO model, int refCount,
                                              List<String> refRoles) {
        if (genType == AiGenTypeEnum.VIDEO) {
            ModelCapability capability = capabilityMatrix.resolveVideoGeneration(model.getModel(), refCount, refRoles);
            if (capability == null) {
                throw exception(AI_PARAM_UNSUPPORTED);
            }
            return capability;
        }
        ModelCapability edit = capabilityMatrix.resolveImageEdit(model.getModel());
        if (edit != null) {
            return edit;
        }
        ModelCapability capability = capabilityMatrix.resolveImageGeneration(model.getModel());
        if (capability == null) {
            // 未在能力矩阵登记（未核实官方能力的模型/参数）一律拒绝
            throw exception(AI_PARAM_UNSUPPORTED);
        }
        return capability;
    }

    private Long createTaskInternal(AiGenerationCreateReqDTO req, Long planId, Long planItemId,
                                    AiPromptSnapshot promptSnapshotOverride) {
        // 幂等快路径：重复 requestId 返回原任务，不重复投递
        AiGenerationTaskDO existing = taskMapper.selectByRequestId(req.getRequestId());
        if (existing != null) {
            return existing.getId();
        }
        AiPromptSnapshot computedSnapshot = validateAndPrepare(req);
        AiPromptSnapshot snapshot = promptSnapshotOverride != null
                && StrUtil.isNotBlank(promptSnapshotOverride.getPromptSnapshot())
                ? promptSnapshotOverride : computedSnapshot;
        String promptSnapshot = snapshot.getPromptSnapshot();
        Long promptId = snapshot.getPromptId() == null ? 0L : snapshot.getPromptId();
        AiGenTypeEnum genType = AiGenTypeEnum.typeOf(req.getGenType());
        AiGenParamsDTO params = req.getParams();
        Long styleId = req.getStyleId() == null ? 0L : req.getStyleId();
        String fingerprint = AiGenerationFingerprint.of(req.getProcessId(), req.getNodeCode(), styleId,
                genType.getType(), req.getModelId(), params, req.getRefMaterialIds(), promptSnapshot);

        String lockKey = "flymoo:ai:fingerprint:" + fingerprint;
        RLock lock = redissonClient == null ? null : redissonClient.getLock(lockKey);
        if (lock != null) {
            lock.lock();
        }
        try {
            // 锁内二次检查：同 requestId 或同业务指纹（进行中/已成功/结果未知）都复用原任务
            AiGenerationTaskDO byRequest = taskMapper.selectByRequestId(req.getRequestId());
            if (byRequest != null) {
                return byRequest.getId();
            }
            // 计划项条目彼此独立，按各自的确定性 requestId 去重，不跨条目复用任务
            if (planId == null) {
                List<AiGenerationTaskDO> sameFingerprint = taskMapper.selectListByFingerprint(fingerprint);
                if (!sameFingerprint.isEmpty()) {
                    return sameFingerprint.get(0).getId();
                }
            }

            AiGenerationTaskDO task = AiGenerationTaskDO.builder()
                    .processId(req.getProcessId())
                    .nodeCode(req.getNodeCode())
                    .styleId(styleId)
                    .genType(genType.getType())
                    .modelId(req.getModelId())
                    .params(params)
                    .refMaterialIds(req.getRefMaterialIds())
                    .promptId(promptId)
                    .promptTemplateCode(StrUtil.nullToEmpty(snapshot.getTemplateCode()))
                    .promptVersion(snapshot.getVersion() == null ? 0 : snapshot.getVersion())
                    .promptVariables(snapshot.getVariables())
                    .promptNegativePrompt(StrUtil.nullToEmpty(snapshot.getNegativePrompt()))
                    .promptSnapshot(promptSnapshot)
                    .requestId(req.getRequestId())
                    .externalTaskId("")
                    .status(AiGenerationStatusEnum.PENDING.getStatus())
                    .errorMsg("")
                    .retryCount(0)
                    .requestFingerprint(fingerprint)
                    .planId(planId)
                    .planItemId(planItemId)
                    // 图片无外部任务，next_poll_time 仅作恢复扫描依据；视频提交后由执行器写退避时间
                    .nextPollTime(LocalDateTime.now())
                    .build();
            try {
                taskMapper.insert(task);
            } catch (DuplicateKeyException ex) {
                // 并发同 requestId：uk_request_id 兜底，返回已存在任务且不重复投递
                return taskMapper.selectByRequestId(req.getRequestId()).getId();
            }
            dispatchAfterCommit(task.getId(), genType);
            return task.getId();
        } finally {
            releaseFingerprintLock(lock);
        }
    }

    /**
     * 锁必须覆盖到事务提交之后：否则并发请求会在前一个事务提交前拿锁并看不到新行，导致重复付费调用。
     */
    private void releaseFingerprintLock(RLock lock) {
        if (lock == null) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    unlockQuietly(lock);
                }
            });
            return;
        }
        unlockQuietly(lock);
    }

    private void unlockQuietly(RLock lock) {
        try {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        } catch (RuntimeException ex) {
            log.warn("[unlockQuietly][释放指纹锁失败：{}]", ex.getMessage());
        }
    }

    @Override
    public List<AiGenerationCallRespDTO> getTaskCalls(Long taskId) {
        validateTaskExists(taskId);
        return callService.listByTaskId(taskId).stream().map(call -> {
            AiGenerationCallRespDTO resp = BeanUtils.toBean(call, AiGenerationCallRespDTO.class);
            // 读侧再脱敏一次，兼容历史未脱敏账本行
            resp.setRequestSnapshot(AiGenerationResultService.sanitizeUnbounded(resp.getRequestSnapshot()));
            resp.setResponseSnapshot(AiGenerationResultService.sanitizeUnbounded(resp.getResponseSnapshot()));
            resp.setOutputSnapshot(AiGenerationResultService.sanitizeUnbounded(resp.getOutputSnapshot()));
            resp.setErrorMsg(AiGenerationResultService.sanitizeUnbounded(resp.getErrorMsg()));
            return resp;
        }).collect(Collectors.toList());
    }

    @Override
    public AiGenerationRespDTO getTask(Long id) {
        return BeanUtils.toBean(validateTaskExists(id), AiGenerationRespDTO.class);
    }

    @Override
    public List<AiGenerationRespDTO> getTaskList(Long processId, String nodeCode) {
        return BeanUtils.toBean(taskMapper.selectListByProcessAndNode(processId, nodeCode),
                AiGenerationRespDTO.class);
    }

    @Override
    public AiGenerationRespDTO refreshTask(Long id) {
        AiGenerationTaskDO task = validateTaskExists(id);
        // 图片无外部任务可查；视频仅 RUNNING 且已提交（external_task_id 非空）才立即查询一次
        if (!AiGenTypeEnum.VIDEO.getType().equals(task.getGenType())
                || !Objects.equals(task.getStatus(), AiGenerationStatusEnum.RUNNING.getStatus())
                || StrUtil.isBlank(task.getExternalTaskId())) {
            return BeanUtils.toBean(task, AiGenerationRespDTO.class);
        }
        RLock lock = redissonClient.getLock(POLL_LOCK_PREFIX + id);
        if (!lock.tryLock()) {
            // job / 其它刷新正在查询同一任务：不阻塞，直接返回本地状态（详设 §7.5）
            return BeanUtils.toBean(task, AiGenerationRespDTO.class);
        }
        try {
            // 刷新不改轮询节奏：RUNNING / 查询异常都不更新 next_poll_time
            TenantUtils.execute(task.getTenantId(), () -> queryAndAdvance(task, false));
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
        return getTask(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void retryTask(AiGenerationRetryReqDTO req) {
        AiGenerationTaskDO task = validateTaskExists(req.getId());
        boolean outcomeUnknown = Objects.equals(task.getStatus(), AiGenerationStatusEnum.OUTCOME_UNKNOWN.getStatus());
        if (!Objects.equals(task.getStatus(), AiGenerationStatusEnum.FAILED.getStatus()) && !outcomeUnknown) {
            throw exception(AI_TASK_STATUS_INVALID);
        }
        if (outcomeUnknown && (!Boolean.TRUE.equals(req.getConfirmedUnknownBilling())
                || StrUtil.isBlank(req.getConfirmReason()))) {
            throw exception(AI_RETRY_CONFIRM_REQUIRED);
        }
        AiGenTypeEnum genType = AiGenTypeEnum.typeOf(task.getGenType());
        if (req.getModelId() != null) {
            validateModel(req.getModelId(), genType);
        }
        // 009：retry 复用同一超分校验（运行期关闭超分后不允许 4K 重试），用生效模型 ID；视频无超分
        if (genType == AiGenTypeEnum.IMAGE) {
            Long effectiveModelId = req.getModelId() != null ? req.getModelId() : task.getModelId();
            if (task.getParams() != null && StrUtil.isNotBlank(task.getParams().getFunction())) {
                // IMAGE_EDIT 无尺寸档位/超分：仅执行超分模型隔离校验
                validateNotUpscaleModel(effectiveModelId);
            } else {
                validateUpscale(task.getParams(), effectiveModelId);
            }
        }
        boolean updated;
        if (outcomeUnknown) {
            Long confirmedBy = SecurityFrameworkUtils.getLoginUserId();
            updated = taskMapper.retryUnknownToPending(req.getId(), req.getModelId(),
                    confirmedBy == null ? 0L : confirmedBy, req.getConfirmReason());
        } else {
            updated = taskMapper.retryToPending(req.getId(), req.getModelId());
        }
        if (!updated) {
            throw exception(AI_TASK_STATUS_INVALID);
        }
        // 视频 retry → PENDING 后重新 submit（执行器 CAS 抢占），图片重新 call（已成功项复用账本）
        dispatchAfterCommit(req.getId(), genType);
    }

    @Override
    public void cancelTask(Long id) {
        validateTaskExists(id);
        // RUNNING 中无法中断远端，标记后由转存前状态校验丢弃迟到结果
        if (!taskMapper.cancel(id)) {
            throw exception(AI_TASK_STATUS_INVALID);
        }
    }

    @Override
    public int cancelRunningByNode(String procInstId, String nodeCode) {
        // AI 任务表存业务主表 id 而非流程实例 ID，先经业务主表反查（015 补拍）
        LaunchProcessDO process = processMapper.selectByProcessInstanceId(procInstId);
        if (process == null) {
            throw exception(LAUNCH_PROCESS_NOT_EXISTS);
        }
        return taskMapper.cancelByProcessAndNode(process.getId(), nodeCode);
    }

    @Override
    public int pollDueTasks() {
        LocalDateTime now = LocalDateTime.now();
        // job 线程无租户上下文：全局扫描，再按任务所属租户投递
        List<AiGenerationTaskDO> pending = TenantUtils.executeIgnore(
                () -> taskMapper.selectDueImagePending(now, IMAGE_RECOVER_LIMIT));
        pending.forEach(task -> TenantUtils.execute(task.getTenantId(),
                () -> imageExecutor.dispatch(task.getId())));
        int failed = TenantUtils.executeIgnore(() -> taskMapper.failTimeoutImage(
                now.minusMinutes(properties.getAi().getImage().getTimeoutMinutes()),
                AI_GENERATION_TIMEOUT.getMsg()));
        // 视频：到期 RUNNING 查询外部任务 + 收敛超时（详设 §7.2 / §7.3）
        int videoDone = pollVideoTasks(now);
        int videoTimeout = TenantUtils.executeIgnore(() -> taskMapper.failTimeoutVideo(
                now.minusMinutes(properties.getAi().getVideoTimeoutMinutes()),
                AI_GENERATION_TIMEOUT.getMsg()));
        // 超时收敛为结果未知后，同步把仍 STARTED 的调用账本标为 OUTCOME_UNKNOWN
        if (failed + videoTimeout > 0) {
            TenantUtils.executeIgnore(() ->
                    callService.markStartedOutcomeUnknownForUnknownTasks(AI_GENERATION_TIMEOUT.getMsg()));
        }
        return pending.size() + failed + videoDone + videoTimeout;
    }

    @Override
    public AiGenerationCapabilityRespDTO getCapability(Long modelId) {
        FlymooProperties.Image image = properties.getAi().getImage();
        FlymooProperties.Upscale upscale = properties.getAi().getUpscale();
        boolean upscaleAvailable = isUpscaleAvailable(upscale);
        AiGenerationCapabilityRespDTO resp = new AiGenerationCapabilityRespDTO();
        ModelCapability capability = capabilityMatrix.byId("WANX_21_T2I");
        String modelCode = null;
        if (modelId != null) {
            AiModelDO model = aiModelService.getModel(modelId);
            modelCode = model == null ? null : model.getModel();
            ModelCapability resolved = model == null ? null : resolveCapabilityForDisplay(model);
            if (resolved != null) {
                capability = resolved;
            }
        }
        resp.setCapabilityId(capability.id());
        resp.setCapabilityKind(capability.kind().name());
        ModelCapability.ParamSpec ratioSpec = capability.requestParam("ratio");
        resp.setRatios(ratioSpec == null || ratioSpec.allowedValues() == null
                ? List.of() : ratioSpec.allowedValues());
        ModelCapability.ParamSpec countSpec = capability.requestParam("count");
        ModelCapability.ParamSpec nSpec = capability.requestParam("n");
        if (countSpec != null && countSpec.maxValue() != null) {
            resp.setMaxCount(countSpec.maxValue().intValue());
        } else if (nSpec != null && nSpec.maxValue() != null) {
            resp.setMaxCount(nSpec.maxValue().intValue());
        }
        ModelCapability.ParamSpec functionSpec = capability.requestParam("function");
        resp.setFunctions(functionSpec == null || functionSpec.allowedValues() == null
                ? List.of() : functionSpec.allowedValues());
        List<AiGenerationCapabilityRespDTO.RefRole> refRoles = new ArrayList<>();
        for (ModelCapability.RefRoleSpec role : capabilityMatrix.supportedRefRoles(modelCode)) {
            AiGenerationCapabilityRespDTO.RefRole item = new AiGenerationCapabilityRespDTO.RefRole();
            item.setRole(role.role());
            item.setMaxCount(role.maxCount());
            item.setProviderField(role.providerField());
            refRoles.add(item);
        }
        resp.setRefRoles(refRoles);
        resp.setNegativePromptEnabled(isParamForwarded(capability, "negativePrompt"));
        resp.setSeedEnabled(isParamForwarded(capability, "seed"));
        resp.setUpscaleEnabled(upscaleAvailable);
        resp.setMaxFactor(upscale.getMaxFactor());
        List<AiGenerationCapabilityRespDTO.SizeTier> tiers = new ArrayList<>();
        // 档位由配置驱动（不硬编码），按目标长边升序下发，前端据此渲染
        image.getTierLongEdge().entrySet().stream()
                .sorted(Map.Entry.comparingByValue())
                .forEach(entry -> {
                    String tier = entry.getKey();
                    int longEdge = entry.getValue();
                    int required = AiImageSizeCalculator.requiredFactor(longEdge, image.getMaxSide());
                    AiGenerationCapabilityRespDTO.SizeTier sizeTier = new AiGenerationCapabilityRespDTO.SizeTier();
                    sizeTier.setTier(tier);
                    sizeTier.setLongEdge(longEdge);
                    sizeTier.setGenLongEdge(Math.min(longEdge, image.getMaxSide()));
                    sizeTier.setUpscaleFactor(AiImageSizeCalculator.clampedFactor(
                            longEdge, image.getMaxSide(), upscale.getMaxFactor()));
                    // 需超分但超分不可用（关闭/未配模型）或所需倍数超界 → 不可选
                    sizeTier.setAvailable(required <= 1
                            || (upscaleAvailable && required <= upscale.getMaxFactor()));
                    tiers.add(sizeTier);
                });
        resp.setSizeTiers(tiers);
        return resp;
    }

    private ModelCapability resolveCapabilityForDisplay(AiModelDO model) {
        ModelCapability edit = capabilityMatrix.resolveImageEdit(model.getModel());
        if (edit != null) {
            return edit;
        }
        ModelCapability image = capabilityMatrix.resolveImageGeneration(model.getModel());
        if (image != null) {
            return image;
        }
        ModelCapability video = capabilityMatrix.resolveVideoGeneration(model.getModel(), 0, List.of());
        if (video != null) {
            return video;
        }
        return null;
    }

    private boolean isParamForwarded(ModelCapability capability, String paramName) {
        ModelCapability.ParamSpec spec = capability.requestParam(paramName);
        return spec != null && spec.forwarded();
    }

    /**
     * 视频轮询扫描：到期 RUNNING 逐任务加锁查询，SUCCEEDED 转存 / FAILED 置失败 / RUNNING 退避（详设 §7.2）。
     * 单任务锁与手动刷新互斥；查询异常不改终态，退避后重试。返回本轮转存成功条数。
     */
    private int pollVideoTasks(LocalDateTime now) {
        List<AiGenerationTaskDO> due = TenantUtils.executeIgnore(
                () -> taskMapper.selectDueVideoRunning(now, VIDEO_POLL_LIMIT));
        int done = 0;
        for (AiGenerationTaskDO task : due) {
            RLock lock = redissonClient.getLock(POLL_LOCK_PREFIX + task.getId());
            if (!lock.tryLock()) {
                continue;
            }
            try {
                done += TenantUtils.execute(task.getTenantId(), () -> queryAndAdvance(task, true));
            } finally {
                if (lock.isHeldByCurrentThread()) {
                    lock.unlock();
                }
            }
        }
        return done;
    }

    /**
     * 查询外部任务并推进状态。{@code scheduleOnRunning=true}（job）时 RUNNING/异常都退避更新 next_poll_time；
     * {@code false}（手动刷新）时不改轮询节奏。SUCCEEDED 转存回写返回 1，其余返回 0。
     */
    private int queryAndAdvance(AiGenerationTaskDO task, boolean scheduleOnRunning) {
        try {
            AiModelDO model = aiModelService.getModel(task.getModelId());
            GenerationContext ctx = contextBuilder.build(task);
            VideoGenerationAdapter adapter = adapterRouter.get(model.getPlatform());
            VideoGenerationAdapter.QueryResult result = adapter.query(task.getExternalTaskId(), ctx);
            switch (result.status()) {
                case SUCCEEDED -> {
                    resultService.transferAndWriteBack(task, result.resultUrls());
                    return 1;
                }
                case FAILED -> resultService.markFailed(task.getId(), result.errorMsg());
                case RUNNING -> {
                    if (scheduleOnRunning) {
                        scheduleNextPoll(task);
                    }
                }
            }
        } catch (Exception ex) {
            // 只记脱敏后的原因：服务商异常常把请求头/密钥带进 message（详设 §8.3）
            log.warn("[queryAndAdvance][taskId({}) 视频查询异常：{}]", task.getId(),
                    AiGenerationResultService.sanitize(ex.getMessage()));
            if (scheduleOnRunning) {
                scheduleNextPoll(task);
            }
        }
        return 0;
    }

    private void scheduleNextPoll(AiGenerationTaskDO task) {
        LocalDateTime next = VideoPollBackoff.nextPollTime(task.getCreateTime(), LocalDateTime.now(),
                properties.getAi().getPollVideoSeconds());
        taskMapper.scheduleNextPoll(task.getId(), next);
    }

    /**
     * 事务提交后再投递，否则异步线程读不到未提交的任务行
     */
    private void dispatchAfterCommit(Long taskId, AiGenTypeEnum genType) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            dispatch(taskId, genType);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            @Override
            public void afterCommit() {
                dispatch(taskId, genType);
            }
        });
    }

    private void dispatch(Long taskId, AiGenTypeEnum genType) {
        if (genType == AiGenTypeEnum.VIDEO) {
            videoExecutor.dispatch(taskId);
        } else {
            imageExecutor.dispatch(taskId);
        }
    }

    private AiGenTypeEnum validateGenType(Integer genType) {
        AiGenTypeEnum type = AiGenTypeEnum.typeOf(genType);
        if (type == null) {
            throw exception(AI_PARAM_UNSUPPORTED);
        }
        return type;
    }

    private AiModelDO validateModel(Long modelId, AiGenTypeEnum genType) {
        AiModelDO model = aiModelService.getModel(modelId);
        if (model == null || !CommonStatusEnum.ENABLE.getStatus().equals(model.getStatus())) {
            throw exception(AI_MODEL_NOT_EXISTS);
        }
        // flymoo genType 与基座 ai_model.type 取值不同（IMAGE 1↔2、VIDEO 2↔4），必须显式映射
        if (genType == null || !genType.getModelType().equals(model.getType())) {
            throw exception(AI_PARAM_UNSUPPORTED);
        }
        if (genType == AiGenTypeEnum.IMAGE
                && !AiPlatformEnum.TONG_YI.getPlatform().equals(model.getPlatform())) {
            throw exception(AI_PARAM_UNSUPPORTED);
        }
        // 在线视频适配器：Seedance（DouBao）与百炼通义万相（TongYi）；Veo/Sora 待核实（011 遗留）
        if (genType == AiGenTypeEnum.VIDEO
                && !AiPlatformEnum.DOU_BAO.getPlatform().equals(model.getPlatform())
                && !AiPlatformEnum.TONG_YI.getPlatform().equals(model.getPlatform())) {
            throw exception(AI_PARAM_UNSUPPORTED);
        }
        return model;
    }

    /**
     * 009 超分校验（详设 §5.8.2）：失败即拒，不产生任务行。create / retry 复用。
     *
     * <p>口径调和：校验用「未钳制的所需倍数」{@link AiImageSizeCalculator#requiredFactor}，
     * 超界档位（required &gt; maxFactor）必须拒绝；而执行 Plan.upscaleFactor 是钳制后的值。
     * 二者经同一 helper 统一，避免「执行倍数被钳制到 maxFactor」误判超界档位可用。</p>
     */
    private void validateUpscale(AiGenParamsDTO params, Long modelId) {
        validateNotUpscaleModel(modelId);
        FlymooProperties.Upscale upscale = properties.getAi().getUpscale();
        FlymooProperties.Image image = properties.getAi().getImage();
        String tier = StrUtil.blankToDefault(params == null ? null : params.getSizeTier(), "1K");
        Integer target = image.getTierLongEdge().get(tier);
        if (target == null) {
            // 未知档位已由 sizeCalculator 拒绝，这里不重复判定
            return;
        }
        int required = AiImageSizeCalculator.requiredFactor(target, image.getMaxSide());
        if (required <= 1) {
            return;
        }
        if (required > upscale.getMaxFactor()) {
            throw exception(AI_PARAM_UNSUPPORTED);
        }
        if (!isUpscaleAvailable(upscale)) {
            throw exception(AI_PARAM_UNSUPPORTED);
        }
    }

    /**
     * 超分模型记录（wanx2.1-imageedit）只服务系统超分，不得作为用户生成/编辑模型。
     */
    private void validateNotUpscaleModel(Long modelId) {
        FlymooProperties.Upscale upscale = properties.getAi().getUpscale();
        if (upscale.getModelId() != null && upscale.getModelId().equals(modelId)) {
            throw exception(AI_PARAM_UNSUPPORTED);
        }
    }

    /**
     * 超分是否可用：总开关开启且已配置超分模型（model-id 非空）。
     */
    private boolean isUpscaleAvailable(FlymooProperties.Upscale upscale) {
        return Boolean.TRUE.equals(upscale.getEnabled()) && upscale.getModelId() != null;
    }

    private AiPromptSnapshot buildPromptSnapshot(AiGenerationCreateReqDTO req) {
        if (req.getPromptId() != null && req.getPromptId() > 0) {
            PromptDO prompt = promptService.getPrompt(req.getPromptId());
            Map<String, String> variables = PromptTemplateRenderer.resolveVariables(
                    prompt.getVariables(),
                    requirementService.resolveWithDefaults(req.getProcessId(), req.getPromptVariables()));
            String system = PromptTemplateRenderer.render(
                    StrUtil.trimToEmpty(prompt.getSystemPrompt()), prompt.getVariables(), variables);
            String user = PromptTemplateRenderer.render(
                    StrUtil.trimToEmpty(prompt.getUserPrompt()), prompt.getVariables(), variables);
            String rendered = StrUtil.isBlank(system) ? user : system + "\n" + user;
            return AiPromptSnapshot.builder()
                    .promptId(prompt.getId())
                    .templateCode(StrUtil.nullToEmpty(prompt.getTemplateCode()))
                    .version(prompt.getVersion() == null ? 0 : prompt.getVersion())
                    .variables(variables)
                    .negativePrompt(StrUtil.nullToEmpty(prompt.getNegativePrompt()))
                    .promptSnapshot(rendered)
                    .build();
        }
        return AiPromptSnapshot.manual(StrUtil.trimToEmpty(req.getPrompt()));
    }

    private AiGenerationTaskDO validateTaskExists(Long id) {
        AiGenerationTaskDO task = taskMapper.selectById(id);
        if (task == null) {
            throw exception(AI_TASK_NOT_EXISTS);
        }
        return task;
    }

}