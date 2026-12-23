package cn.iocoder.flymo.module.flymoo.service.aigeneration;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.flymo.framework.common.util.object.BeanUtils;
import cn.iocoder.flymo.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenParamsDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationCallRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationCreateReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationPlanCallSummaryRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationPlanCreateReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationPlanItemReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationPlanItemRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationPlanItemRetryReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationPlanMatrixDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationPlanRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationRetryReqDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationCallDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationPlanDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationPlanItemDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationTaskDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationPlanItemMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationPlanMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationTaskMapper;
import cn.iocoder.flymo.module.flymoo.enums.AiGenTypeEnum;
import cn.iocoder.flymo.module.flymoo.enums.AiGenerationStatusEnum;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.flymo.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_PLAN_ITEM_NOT_EXISTS;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_PLAN_MATRIX_INVALID;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_PLAN_NOT_EXISTS;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_PLAN_OVERWRITE_CONFIRM_REQUIRED;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_PLAN_QUOTA_EXCEEDED;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_PLAN_SECONDARY_APPROVAL_REQUIRED;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_PLAN_STATUS_INVALID;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_RETRY_CONFIRM_REQUIRED;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_TASK_NOT_EXISTS;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_TASK_STATUS_INVALID;

/**
 * AI 生成计划 Service 实现：预览落库 → 显式审批 CAS → 才创建任务；矩阵展开、配额阈值与二次审批；
 * 条目级选择性重跑与按矩阵/计划账本汇总。
 */
@Service
@Validated
public class AiGenerationPlanServiceImpl implements AiGenerationPlanService {

    @Resource
    private AiGenerationPlanMapper planMapper;

    @Resource
    private AiGenerationPlanItemMapper planItemMapper;

    @Resource
    private AiGenerationTaskMapper taskMapper;

    @Resource
    private AiGenerationService aiGenerationService;

    @Resource
    private AiGenerationCallService aiGenerationCallService;

    @Value("${flymoo.ai.plan.approval-threshold:8}")
    private int approvalThreshold = 8;

    @Value("${flymoo.ai.plan.max-items:100}")
    private int maxItems = 100;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AiGenerationPlanRespDTO preview(AiGenerationPlanCreateReqDTO req) {
        AiGenerationPlanDO existing = planMapper.selectByRequestId(req.getRequestId());
        if (existing != null) {
            return toResp(existing);
        }
        List<AiGenerationPlanItemReqDTO> itemReqs = req.getItems();
        if (CollUtil.isEmpty(itemReqs)) {
            itemReqs = new ArrayList<>();
            itemReqs.add(new AiGenerationPlanItemReqDTO());
        }
        List<Map<String, AiGenerationPlanMatrixDTO.Value>> combinations =
                resolveMatrixCombinations(req.getMatrix(), itemReqs.size());
        int totalItems = combinations.size() * itemReqs.size();
        boolean requiresSecondary = totalItems > approvalThreshold;

        AiGenTypeEnum genType = AiGenTypeEnum.typeOf(req.getGenType());
        Long styleId = req.getStyleId() == null ? 0L : req.getStyleId();

        List<AiGenerationPlanItemDO> items = new ArrayList<>();
        for (int i = 0; i < itemReqs.size(); i++) {
            AiGenerationPlanItemReqDTO itemReq = itemReqs.get(i);
            if (itemReq == null) {
                itemReq = new AiGenerationPlanItemReqDTO();
            }
            Long itemStyleId = itemReq.getStyleId() != null ? itemReq.getStyleId() : styleId;
            Integer itemGenType = itemReq.getGenType() != null ? itemReq.getGenType() : req.getGenType();
            Long itemModelId = itemReq.getModelId() != null ? itemReq.getModelId() : req.getModelId();
            List<Long> refs = itemReq.getRefMaterialIds() != null
                    ? new ArrayList<>(itemReq.getRefMaterialIds())
                    : (req.getRefMaterialIds() == null ? null : new ArrayList<>(req.getRefMaterialIds()));
            Long promptId = itemReq.getPromptId() != null ? itemReq.getPromptId() : req.getPromptId();
            boolean templateMode = promptId != null && promptId > 0;
            Map<String, String> promptVariables = itemReq.getPromptVariables() != null
                    ? new LinkedHashMap<>(itemReq.getPromptVariables())
                    : (req.getPromptVariables() == null ? null : new LinkedHashMap<>(req.getPromptVariables()));
            String basePrompt = itemReq.getPrompt() != null ? itemReq.getPrompt() : req.getPrompt();
            String baseLabel = StrUtil.blankToDefault(itemReq.getLabel(), "条目" + (i + 1));
            for (Map<String, AiGenerationPlanMatrixDTO.Value> combination : combinations) {
                AiGenParamsDTO params = copyParams(itemReq.getParams() != null
                        ? itemReq.getParams() : req.getParams());
                Map<String, String> matrixValues = new LinkedHashMap<>();
                List<String> promptFragments = new ArrayList<>();
                List<String> valueLabels = new ArrayList<>();
                for (Map.Entry<String, AiGenerationPlanMatrixDTO.Value> entry : combination.entrySet()) {
                    AiGenerationPlanMatrixDTO.Value value = entry.getValue();
                    matrixValues.put(entry.getKey(), value.getValue());
                    valueLabels.add(StrUtil.blankToDefault(value.getLabel(), value.getValue()));
                    if (StrUtil.isNotBlank(value.getPrompt())) {
                        promptFragments.add(value.getPrompt().trim());
                    }
                    mergeParams(params, value.getParams());
                }
                String fragment = String.join("，", promptFragments);
                String mergedPrompt = basePrompt;
                if (!templateMode && StrUtil.isNotBlank(fragment)) {
                    mergedPrompt = StrUtil.isBlank(basePrompt) ? fragment : basePrompt + "\n" + fragment;
                }
                String label = combination.isEmpty()
                        ? baseLabel : baseLabel + " · " + String.join(" / ", valueLabels);
                String requestPrompt = templateMode ? basePrompt : mergedPrompt;

                AiGenerationCreateReqDTO createReq = buildCreateReq(req.getProcessId(), req.getNodeCode(),
                        itemStyleId, itemGenType, itemModelId, params, refs, promptId, promptVariables,
                        requestPrompt, "preview:" + req.getRequestId());
                AiPromptSnapshot snapshot = aiGenerationService.prepareCreateRequest(createReq);
                if (templateMode && StrUtil.isNotBlank(fragment)) {
                    snapshot = appendPromptFragment(snapshot, fragment);
                }
                String fingerprint = AiGenerationFingerprint.of(req.getProcessId(), req.getNodeCode(), itemStyleId,
                        itemGenType, itemModelId, createReq.getParams(), refs, snapshot.getPromptSnapshot());
                items.add(AiGenerationPlanItemDO.builder()
                        .itemIndex(items.size())
                        .label(label)
                        .styleId(itemStyleId)
                        .genType(itemGenType)
                        .modelId(itemModelId)
                        .params(createReq.getParams())
                        .refMaterialIds(refs)
                        .promptId(snapshot.getPromptId() == null ? 0L : snapshot.getPromptId())
                        .promptTemplateCode(StrUtil.nullToEmpty(snapshot.getTemplateCode()))
                        .promptVersion(snapshot.getVersion() == null ? 0 : snapshot.getVersion())
                        .promptVariables(snapshot.getVariables())
                        .promptNegativePrompt(StrUtil.nullToEmpty(snapshot.getNegativePrompt()))
                        .prompt(templateMode ? basePrompt : mergedPrompt)
                        .promptSnapshot(snapshot.getPromptSnapshot())
                        .requestFingerprint(fingerprint)
                        .matrixValues(combination.isEmpty() ? null : matrixValues)
                        .taskId(0L)
                        .build());
            }
        }

        AiGenerationPlanDO plan = AiGenerationPlanDO.builder()
                .requestId(req.getRequestId())
                .processId(req.getProcessId())
                .nodeCode(req.getNodeCode())
                .styleId(styleId)
                .genType(genType == null ? req.getGenType() : genType.getType())
                .status(AiGenerationPlanDO.STATUS_PENDING_APPROVAL)
                .approvedBy(0L)
                .itemCount(totalItems)
                .approvalThreshold(approvalThreshold)
                .requiresSecondaryApproval(requiresSecondary)
                .matrix(hasMatrix(req.getMatrix()) ? req.getMatrix() : null)
                .build();
        try {
            planMapper.insert(plan);
        } catch (DuplicateKeyException ex) {
            AiGenerationPlanDO raced = planMapper.selectByRequestId(req.getRequestId());
            if (raced != null) {
                return toResp(raced);
            }
            throw ex;
        }
        for (AiGenerationPlanItemDO item : items) {
            item.setPlanId(plan.getId());
            planItemMapper.insert(item);
        }
        return toResp(plan);
    }

    @Override
    public AiGenerationPlanRespDTO getPlan(Long id) {
        return toResp(validatePlanExists(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean approve(Long id) {
        AiGenerationPlanDO plan = validatePlanExists(id);
        if (AiGenerationPlanDO.STATUS_APPROVED.equals(plan.getStatus())) {
            return true;
        }
        if (AiGenerationPlanDO.STATUS_PENDING_SECONDARY_APPROVAL.equals(plan.getStatus())) {
            throw exception(AI_PLAN_SECONDARY_APPROVAL_REQUIRED);
        }
        if (!AiGenerationPlanDO.STATUS_PENDING_APPROVAL.equals(plan.getStatus())) {
            throw exception(AI_PLAN_STATUS_INVALID);
        }
        Long approvedBy = SecurityFrameworkUtils.getLoginUserId();
        long approver = approvedBy == null ? 0L : approvedBy;
        if (Boolean.TRUE.equals(plan.getRequiresSecondaryApproval())) {
            boolean updated = planMapper.approveToPendingSecondary(id, approver, LocalDateTime.now());
            if (!updated) {
                AiGenerationPlanDO latest = validatePlanExists(id);
                if (AiGenerationPlanDO.STATUS_PENDING_SECONDARY_APPROVAL.equals(latest.getStatus())
                        || AiGenerationPlanDO.STATUS_APPROVED.equals(latest.getStatus())) {
                    return true;
                }
                throw exception(AI_PLAN_STATUS_INVALID);
            }
            return true;
        }
        boolean updated = planMapper.approve(id, approver, LocalDateTime.now());
        if (!updated) {
            AiGenerationPlanDO latest = validatePlanExists(id);
            if (AiGenerationPlanDO.STATUS_APPROVED.equals(latest.getStatus())) {
                return true;
            }
            throw exception(AI_PLAN_STATUS_INVALID);
        }
        createTasksForPlan(plan);
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean secondApprove(Long id) {
        AiGenerationPlanDO plan = validatePlanExists(id);
        if (AiGenerationPlanDO.STATUS_APPROVED.equals(plan.getStatus())) {
            return true;
        }
        if (!Boolean.TRUE.equals(plan.getRequiresSecondaryApproval())
                || !AiGenerationPlanDO.STATUS_PENDING_SECONDARY_APPROVAL.equals(plan.getStatus())) {
            throw exception(AI_PLAN_STATUS_INVALID);
        }
        Long secondaryBy = SecurityFrameworkUtils.getLoginUserId();
        boolean updated = planMapper.secondaryApprove(id, secondaryBy == null ? 0L : secondaryBy,
                LocalDateTime.now());
        if (!updated) {
            AiGenerationPlanDO latest = validatePlanExists(id);
            if (AiGenerationPlanDO.STATUS_APPROVED.equals(latest.getStatus())) {
                return true;
            }
            throw exception(AI_PLAN_STATUS_INVALID);
        }
        createTasksForPlan(plan);
        return true;
    }

    private void createTasksForPlan(AiGenerationPlanDO plan) {
        List<AiGenerationPlanItemDO> items = planItemMapper.selectListByPlanId(plan.getId());
        for (AiGenerationPlanItemDO item : items) {
            String requestId = "plan:" + plan.getId() + ":item:" + item.getId();
            AiGenerationCreateReqDTO createReq = buildItemCreateReq(plan, item, requestId);
            Long taskId = aiGenerationService.createPlanTask(createReq, plan.getId(), item.getId(),
                    snapshotOf(item));
            planItemMapper.updateTaskId(item.getId(), taskId);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean cancel(Long id) {
        AiGenerationPlanDO plan = validatePlanExists(id);
        if (AiGenerationPlanDO.STATUS_CANCELED.equals(plan.getStatus())) {
            return true;
        }
        if (!AiGenerationPlanDO.STATUS_PENDING_APPROVAL.equals(plan.getStatus())
                && !AiGenerationPlanDO.STATUS_PENDING_SECONDARY_APPROVAL.equals(plan.getStatus())) {
            throw exception(AI_PLAN_STATUS_INVALID);
        }
        if (!planMapper.cancel(id)) {
            AiGenerationPlanDO latest = validatePlanExists(id);
            if (AiGenerationPlanDO.STATUS_CANCELED.equals(latest.getStatus())) {
                return true;
            }
            throw exception(AI_PLAN_STATUS_INVALID);
        }
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean retryItem(AiGenerationPlanItemRetryReqDTO req) {
        AiGenerationPlanItemDO item = planItemMapper.selectById(req.getPlanItemId());
        if (item == null) {
            throw exception(AI_PLAN_ITEM_NOT_EXISTS);
        }
        AiGenerationPlanDO plan = validatePlanExists(item.getPlanId());
        if (!AiGenerationPlanDO.STATUS_APPROVED.equals(plan.getStatus())) {
            throw exception(AI_PLAN_STATUS_INVALID);
        }
        AiGenerationTaskDO task = item.getTaskId() == null || item.getTaskId() <= 0
                ? null : taskMapper.selectById(item.getTaskId());
        if (task == null) {
            throw exception(AI_TASK_NOT_EXISTS);
        }
        Integer status = task.getStatus();
        if (Objects.equals(status, AiGenerationStatusEnum.OUTCOME_UNKNOWN.getStatus())) {
            if (!Boolean.TRUE.equals(req.getConfirmedUnknownBilling())
                    || StrUtil.isBlank(req.getConfirmReason())) {
                throw exception(AI_RETRY_CONFIRM_REQUIRED);
            }
            AiGenerationRetryReqDTO retryReq = new AiGenerationRetryReqDTO();
            retryReq.setId(task.getId());
            retryReq.setConfirmedUnknownBilling(true);
            retryReq.setConfirmReason(req.getConfirmReason());
            aiGenerationService.retryTask(retryReq);
            return true;
        }
        if (Objects.equals(status, AiGenerationStatusEnum.FAILED.getStatus())) {
            AiGenerationRetryReqDTO retryReq = new AiGenerationRetryReqDTO();
            retryReq.setId(task.getId());
            aiGenerationService.retryTask(retryReq);
            return true;
        }
        if (Objects.equals(status, AiGenerationStatusEnum.SUCCEEDED.getStatus())) {
            if (!Boolean.TRUE.equals(req.getConfirmedOverwrite())) {
                throw exception(AI_PLAN_OVERWRITE_CONFIRM_REQUIRED);
            }
            long itemTaskCount = taskMapper.selectListByPlanId(plan.getId()).stream()
                    .filter(t -> Objects.equals(t.getPlanItemId(), item.getId())).count();
            String requestId = "plan:" + plan.getId() + ":item:" + item.getId() + ":r" + (itemTaskCount + 1);
            AiGenerationCreateReqDTO createReq = buildItemCreateReq(plan, item, requestId);
            Long newTaskId = aiGenerationService.createPlanTask(createReq, plan.getId(), item.getId(),
                    snapshotOf(item));
            planItemMapper.updateTaskId(item.getId(), newTaskId);
            return true;
        }
        throw exception(AI_TASK_STATUS_INVALID);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int retryFailed(Long planId) {
        AiGenerationPlanDO plan = validatePlanExists(planId);
        if (!AiGenerationPlanDO.STATUS_APPROVED.equals(plan.getStatus())) {
            throw exception(AI_PLAN_STATUS_INVALID);
        }
        List<AiGenerationPlanItemDO> items = planItemMapper.selectListByPlanId(planId);
        int retried = 0;
        for (AiGenerationPlanItemDO item : items) {
            if (item.getTaskId() == null || item.getTaskId() <= 0) {
                continue;
            }
            AiGenerationTaskDO task = taskMapper.selectById(item.getTaskId());
            if (task == null || !Objects.equals(task.getStatus(), AiGenerationStatusEnum.FAILED.getStatus())) {
                continue;
            }
            AiGenerationRetryReqDTO retryReq = new AiGenerationRetryReqDTO();
            retryReq.setId(task.getId());
            aiGenerationService.retryTask(retryReq);
            retried++;
        }
        return retried;
    }

    @Override
    public AiGenerationPlanCallSummaryRespDTO getPlanCalls(Long planId) {
        AiGenerationPlanDO plan = validatePlanExists(planId);
        List<AiGenerationPlanItemDO> items = planItemMapper.selectListByPlanId(plan.getId());
        List<AiGenerationCallDO> calls = aiGenerationCallService.listByPlanId(plan.getId());

        AiGenerationPlanCallSummaryRespDTO resp = new AiGenerationPlanCallSummaryRespDTO();
        resp.setPlanId(plan.getId());
        resp.setTotalCalls(calls.size());
        resp.setStartedCalls(countByStatus(calls, AiGenerationCallDO.STATUS_STARTED));
        resp.setSucceededCalls(countByStatus(calls, AiGenerationCallDO.STATUS_SUCCEEDED));
        resp.setFailedCalls(countByStatus(calls, AiGenerationCallDO.STATUS_FAILED));
        resp.setOutcomeUnknownCalls(countByStatus(calls, AiGenerationCallDO.STATUS_OUTCOME_UNKNOWN));

        Map<Long, List<AiGenerationCallDO>> callsByItem = new LinkedHashMap<>();
        for (AiGenerationCallDO call : calls) {
            if (call.getPlanItemId() != null) {
                callsByItem.computeIfAbsent(call.getPlanItemId(), key -> new ArrayList<>()).add(call);
            }
        }
        List<AiGenerationPlanCallSummaryRespDTO.ItemSummary> itemSummaries = new ArrayList<>();
        for (AiGenerationPlanItemDO item : items) {
            List<AiGenerationCallDO> itemCalls = callsByItem.getOrDefault(item.getId(), List.of());
            AiGenerationPlanCallSummaryRespDTO.ItemSummary summary = new AiGenerationPlanCallSummaryRespDTO.ItemSummary();
            summary.setPlanItemId(item.getId());
            summary.setItemIndex(item.getItemIndex());
            summary.setLabel(item.getLabel());
            summary.setMatrixValues(item.getMatrixValues() == null
                    ? null : new LinkedHashMap<>(item.getMatrixValues()));
            summary.setTaskId(item.getTaskId());
            if (item.getTaskId() != null && item.getTaskId() > 0) {
                AiGenerationTaskDO task = taskMapper.selectById(item.getTaskId());
                if (task != null) {
                    summary.setTaskStatus(task.getStatus());
                }
            }
            summary.setTotalCalls(itemCalls.size());
            summary.setStartedCalls(countByStatus(itemCalls, AiGenerationCallDO.STATUS_STARTED));
            summary.setSucceededCalls(countByStatus(itemCalls, AiGenerationCallDO.STATUS_SUCCEEDED));
            summary.setFailedCalls(countByStatus(itemCalls, AiGenerationCallDO.STATUS_FAILED));
            summary.setOutcomeUnknownCalls(countByStatus(itemCalls, AiGenerationCallDO.STATUS_OUTCOME_UNKNOWN));
            summary.setCalls(itemCalls.stream().map(this::toSanitizedCallResp).toList());
            itemSummaries.add(summary);
        }
        resp.setItems(itemSummaries);
        return resp;
    }

    private int countByStatus(List<AiGenerationCallDO> calls, String status) {
        return (int) calls.stream().filter(call -> Objects.equals(call.getStatus(), status)).count();
    }

    private AiGenerationCallRespDTO toSanitizedCallResp(AiGenerationCallDO call) {
        AiGenerationCallRespDTO resp = BeanUtils.toBean(call, AiGenerationCallRespDTO.class);
        resp.setRequestSnapshot(AiGenerationResultService.sanitizeUnbounded(resp.getRequestSnapshot()));
        resp.setResponseSnapshot(AiGenerationResultService.sanitizeUnbounded(resp.getResponseSnapshot()));
        resp.setOutputSnapshot(AiGenerationResultService.sanitizeUnbounded(resp.getOutputSnapshot()));
        resp.setErrorMsg(AiGenerationResultService.sanitizeUnbounded(resp.getErrorMsg()));
        return resp;
    }

    private boolean hasMatrix(AiGenerationPlanMatrixDTO matrix) {
        return matrix != null && CollUtil.isNotEmpty(matrix.getDimensions());
    }

    private List<Map<String, AiGenerationPlanMatrixDTO.Value>> resolveMatrixCombinations(
            AiGenerationPlanMatrixDTO matrix, int baseItemCount) {
        List<Map<String, AiGenerationPlanMatrixDTO.Value>> combinations = new ArrayList<>();
        combinations.add(new LinkedHashMap<>());
        if (!hasMatrix(matrix)) {
            if (baseItemCount > maxItems) {
                throw exception(AI_PLAN_QUOTA_EXCEEDED, baseItemCount, maxItems);
            }
            return combinations;
        }
        Set<String> dimensionNames = new HashSet<>();
        long combinationCount = 1;
        List<AiGenerationPlanMatrixDTO.Dimension> dimensions = new ArrayList<>();
        for (AiGenerationPlanMatrixDTO.Dimension dimension : matrix.getDimensions()) {
            if (dimension == null || StrUtil.isBlank(dimension.getDimension())) {
                throw exception(AI_PLAN_MATRIX_INVALID, "维度编码不能为空");
            }
            String name = dimension.getDimension().trim();
            dimension.setDimension(name);
            if (!dimensionNames.add(name)) {
                throw exception(AI_PLAN_MATRIX_INVALID, "维度重复：" + name);
            }
            if (CollUtil.isEmpty(dimension.getValues())) {
                throw exception(AI_PLAN_MATRIX_INVALID, "维度 " + name + " 的取值不能为空");
            }
            Set<String> valueKeys = new HashSet<>();
            for (AiGenerationPlanMatrixDTO.Value value : dimension.getValues()) {
                if (value == null || StrUtil.isBlank(value.getValue())) {
                    throw exception(AI_PLAN_MATRIX_INVALID, "维度 " + name + " 存在空取值");
                }
                String valueKey = value.getValue().trim();
                value.setValue(valueKey);
                if (!valueKeys.add(valueKey)) {
                    throw exception(AI_PLAN_MATRIX_INVALID, "维度 " + name + " 的取值重复：" + valueKey);
                }
            }
            if (combinationCount > maxItems || dimension.getValues().size() > maxItems) {
                throw exception(AI_PLAN_QUOTA_EXCEEDED, maxItems + 1, maxItems);
            }
            combinationCount = combinationCount * dimension.getValues().size();
            if (combinationCount > maxItems) {
                throw exception(AI_PLAN_QUOTA_EXCEEDED, combinationCount, maxItems);
            }
            dimensions.add(dimension);
        }
        long totalItems = combinationCount * baseItemCount;
        if (totalItems > maxItems) {
            throw exception(AI_PLAN_QUOTA_EXCEEDED, totalItems, maxItems);
        }
        for (AiGenerationPlanMatrixDTO.Dimension dimension : dimensions) {
            List<Map<String, AiGenerationPlanMatrixDTO.Value>> next = new ArrayList<>();
            for (Map<String, AiGenerationPlanMatrixDTO.Value> existing : combinations) {
                for (AiGenerationPlanMatrixDTO.Value value : dimension.getValues()) {
                    Map<String, AiGenerationPlanMatrixDTO.Value> merged = new LinkedHashMap<>(existing);
                    merged.put(dimension.getDimension(), value);
                    next.add(merged);
                }
            }
            combinations = next;
        }
        return combinations;
    }

    private AiPromptSnapshot appendPromptFragment(AiPromptSnapshot snapshot, String fragment) {
        String base = StrUtil.nullToEmpty(snapshot.getPromptSnapshot());
        String merged = StrUtil.isBlank(base) ? fragment : base + "\n" + fragment;
        return AiPromptSnapshot.builder()
                .promptId(snapshot.getPromptId())
                .templateCode(snapshot.getTemplateCode())
                .version(snapshot.getVersion())
                .variables(snapshot.getVariables() == null
                        ? new LinkedHashMap<>() : new LinkedHashMap<>(snapshot.getVariables()))
                .negativePrompt(snapshot.getNegativePrompt())
                .promptSnapshot(merged)
                .build();
    }

    private void mergeParams(AiGenParamsDTO target, AiGenParamsDTO override) {
        if (override == null) {
            return;
        }
        if (override.getSizeTier() != null) {
            target.setSizeTier(override.getSizeTier());
        }
        if (override.getRatio() != null) {
            target.setRatio(override.getRatio());
        }
        if (override.getCount() != null) {
            target.setCount(override.getCount());
        }
        if (override.getDurationSeconds() != null) {
            target.setDurationSeconds(override.getDurationSeconds());
        }
        if (override.getAudioEnabled() != null) {
            target.setAudioEnabled(override.getAudioEnabled());
        }
        if (override.getNegativePrompt() != null) {
            target.setNegativePrompt(override.getNegativePrompt());
        }
        if (override.getSeed() != null) {
            target.setSeed(override.getSeed());
        }
        if (override.getRefRoles() != null) {
            target.setRefRoles(override.getRefRoles());
        }
        if (override.getFunction() != null) {
            target.setFunction(override.getFunction());
        }
        if (override.getBaseImageUrl() != null) {
            target.setBaseImageUrl(override.getBaseImageUrl());
        }
        if (override.getMaskImageUrl() != null) {
            target.setMaskImageUrl(override.getMaskImageUrl());
        }
        if (override.getN() != null) {
            target.setN(override.getN());
        }
        if (override.getStrength() != null) {
            target.setStrength(override.getStrength());
        }
        if (override.getTopScale() != null) {
            target.setTopScale(override.getTopScale());
        }
        if (override.getBottomScale() != null) {
            target.setBottomScale(override.getBottomScale());
        }
        if (override.getLeftScale() != null) {
            target.setLeftScale(override.getLeftScale());
        }
        if (override.getRightScale() != null) {
            target.setRightScale(override.getRightScale());
        }
        if (override.getUpscaleFactor() != null) {
            target.setUpscaleFactor(override.getUpscaleFactor());
        }
        if (override.getIsSketch() != null) {
            target.setIsSketch(override.getIsSketch());
        }
        target.getUndeclaredFields().putAll(override.getUndeclaredFields());
    }

    private AiPromptSnapshot snapshotOf(AiGenerationPlanItemDO item) {
        Map<String, String> variables = item.getPromptVariables() == null
                ? new LinkedHashMap<>() : new LinkedHashMap<>(item.getPromptVariables());
        return AiPromptSnapshot.builder()
                .promptId(item.getPromptId() == null ? 0L : item.getPromptId())
                .templateCode(StrUtil.nullToEmpty(item.getPromptTemplateCode()))
                .version(item.getPromptVersion() == null ? 0 : item.getPromptVersion())
                .variables(variables)
                .negativePrompt(StrUtil.nullToEmpty(item.getPromptNegativePrompt()))
                .promptSnapshot(StrUtil.blankToDefault(item.getPromptSnapshot(), item.getPrompt()))
                .build();
    }

    private AiGenerationCreateReqDTO buildItemCreateReq(AiGenerationPlanDO plan, AiGenerationPlanItemDO item,
                                                        String requestId) {
        String prompt = StrUtil.blankToDefault(item.getPromptSnapshot(), item.getPrompt());
        return buildCreateReq(plan.getProcessId(), plan.getNodeCode(), item.getStyleId(), item.getGenType(),
                item.getModelId(), copyParams(item.getParams()),
                item.getRefMaterialIds() == null ? null : new ArrayList<>(item.getRefMaterialIds()),
                0L, null, prompt, requestId);
    }

    private AiGenerationCreateReqDTO buildCreateReq(Long processId, String nodeCode, Long styleId, Integer genType,
                                                    Long modelId, AiGenParamsDTO params, List<Long> refs,
                                                    Long promptId, Map<String, String> promptVariables,
                                                    String prompt, String requestId) {
        AiGenerationCreateReqDTO createReq = new AiGenerationCreateReqDTO();
        createReq.setRequestId(requestId);
        createReq.setProcessId(processId);
        createReq.setNodeCode(nodeCode);
        createReq.setStyleId(styleId);
        createReq.setGenType(genType);
        createReq.setModelId(modelId);
        createReq.setParams(params);
        createReq.setRefMaterialIds(refs);
        createReq.setPromptId(promptId);
        createReq.setPromptVariables(promptVariables);
        createReq.setPrompt(prompt);
        return createReq;
    }

    private AiGenParamsDTO copyParams(AiGenParamsDTO src) {
        AiGenParamsDTO copy = new AiGenParamsDTO();
        if (src == null) {
            return copy;
        }
        copy.setSizeTier(src.getSizeTier());
        copy.setRatio(src.getRatio());
        copy.setCount(src.getCount());
        copy.setDurationSeconds(src.getDurationSeconds());
        copy.setAudioEnabled(src.getAudioEnabled());
        copy.setNegativePrompt(src.getNegativePrompt());
        copy.setSeed(src.getSeed());
        copy.setRefRoles(src.getRefRoles());
        copy.setFunction(src.getFunction());
        copy.setBaseImageUrl(src.getBaseImageUrl());
        copy.setMaskImageUrl(src.getMaskImageUrl());
        copy.setN(src.getN());
        copy.setStrength(src.getStrength());
        copy.setTopScale(src.getTopScale());
        copy.setBottomScale(src.getBottomScale());
        copy.setLeftScale(src.getLeftScale());
        copy.setRightScale(src.getRightScale());
        copy.setUpscaleFactor(src.getUpscaleFactor());
        copy.setIsSketch(src.getIsSketch());
        copy.copyTrackingFrom(src);
        return copy;
    }

    private AiGenerationPlanDO validatePlanExists(Long id) {
        AiGenerationPlanDO plan = planMapper.selectById(id);
        if (plan == null) {
            throw exception(AI_PLAN_NOT_EXISTS);
        }
        return plan;
    }

    private AiGenerationPlanRespDTO toResp(AiGenerationPlanDO plan) {
        AiGenerationPlanRespDTO resp = BeanUtils.toBean(plan, AiGenerationPlanRespDTO.class);
        List<AiGenerationPlanItemDO> items = planItemMapper.selectListByPlanId(plan.getId());
        List<AiGenerationPlanItemRespDTO> itemResps = new ArrayList<>();
        for (AiGenerationPlanItemDO item : items) {
            AiGenerationPlanItemRespDTO itemResp = BeanUtils.toBean(item, AiGenerationPlanItemRespDTO.class);
            AiGenerationTaskDO task = item.getTaskId() == null || item.getTaskId() <= 0
                    ? null : taskMapper.selectById(item.getTaskId());
            if (task != null) {
                itemResp.setTaskStatus(task.getStatus());
                itemResp.setTaskErrorMsg(task.getErrorMsg());
            }
            itemResps.add(itemResp);
        }
        resp.setItems(itemResps);
        return resp;
    }

}
