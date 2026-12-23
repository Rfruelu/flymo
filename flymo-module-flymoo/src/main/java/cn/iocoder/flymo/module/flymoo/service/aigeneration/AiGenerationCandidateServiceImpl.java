package cn.iocoder.flymo.module.flymoo.service.aigeneration;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.flymo.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationCandidateRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.nodeoutput.vo.ImageAssetDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.nodeoutput.vo.VideoAssetDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationCandidateDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationTaskDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.material.MaterialDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationCandidateMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationTaskMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.material.MaterialMapper;
import cn.iocoder.flymo.module.flymoo.enums.AiCandidateSelectStatusEnum;
import cn.iocoder.flymo.module.flymoo.enums.AiCandidateSourceEnum;
import cn.iocoder.flymo.module.flymoo.enums.AiGenTypeEnum;
import cn.iocoder.flymo.module.flymoo.enums.AiGenerationStatusEnum;
import cn.iocoder.flymo.module.flymoo.enums.MaterialTypeEnum;
import cn.iocoder.flymo.module.flymoo.service.nodeoutput.LaunchNodeOutputService;
import jakarta.annotation.Resource;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.flymo.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_CANDIDATE_LEGACY_TASK;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_CANDIDATE_MATERIAL_MISMATCH;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_CANDIDATE_NOT_FOUND;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_CANDIDATE_NOT_SELECTED;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_CANDIDATE_SCOPE_MISMATCH;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_CANDIDATE_STATUS_INVALID;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_CANDIDATE_TASK_NOT_READY;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_TASK_NOT_EXISTS;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.MATERIAL_NOT_EXISTS;

/**
 * AI 生成候选结果管理与节点回写 Service 实现类（031）
 */
@Service
@Validated
public class AiGenerationCandidateServiceImpl implements AiGenerationCandidateService {

    private static final String RESULT_LOCK_PREFIX = "flymoo:ai:result:task:";

    @Resource
    private AiGenerationTaskMapper taskMapper;

    @Resource
    private AiGenerationCandidateMapper candidateMapper;

    @Resource
    private MaterialMapper materialMapper;

    @Resource
    private LaunchNodeOutputService nodeOutputService;

    @Resource
    private RedissonClient redissonClient;

    @Override
    public List<AiGenerationCandidateRespDTO> getCandidateList(Long taskId) {
        AiGenerationTaskDO task = validateTaskExists(taskId);
        List<AiGenerationCandidateDO> candidates = candidateMapper.selectListByTaskId(taskId);
        return toRespList(task, candidates);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AiGenerationCandidateRespDTO select(Long taskId, Long candidateId) {
        return withTaskLock(taskId, () -> {
            AiGenerationTaskDO task = validateTaskReady(taskId);
            List<AiGenerationCandidateDO> candidates = candidateMapper.selectListByTaskId(taskId);
            validateLegacy(candidates);
            AiGenerationCandidateDO candidate = validateCandidateInTask(taskId, candidateId);
            if (AiCandidateSelectStatusEnum.DISCARDED.getStatus().equals(candidate.getSelectStatus())) {
                throw exception(AI_CANDIDATE_STATUS_INVALID);
            }
            if (!AiCandidateSelectStatusEnum.SELECTED.getStatus().equals(candidate.getSelectStatus())) {
                candidateMapper.clearSelected(taskId, candidateId);
                if (!candidateMapper.markSelected(candidateId, currentUserId(), LocalDateTime.now())) {
                    throw exception(AI_CANDIDATE_STATUS_INVALID);
                }
            }
            List<AiGenerationCandidateDO> latest = candidateMapper.selectListByTaskId(taskId);
            writeBackSelected(task, latest);
            AiGenerationCandidateDO selected = findSelected(latest);
            return toResp(task, selected, indexById(latest));
        });
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean discard(Long taskId, Long candidateId) {
        return withTaskLock(taskId, () -> {
            validateTaskReady(taskId);
            List<AiGenerationCandidateDO> candidates = candidateMapper.selectListByTaskId(taskId);
            validateLegacy(candidates);
            AiGenerationCandidateDO candidate = validateCandidateInTask(taskId, candidateId);
            if (AiCandidateSelectStatusEnum.DISCARDED.getStatus().equals(candidate.getSelectStatus())) {
                return true;
            }
            if (AiCandidateSelectStatusEnum.SELECTED.getStatus().equals(candidate.getSelectStatus())) {
                throw exception(AI_CANDIDATE_STATUS_INVALID);
            }
            if (!candidateMapper.markDiscarded(candidateId)) {
                throw exception(AI_CANDIDATE_STATUS_INVALID);
            }
            return true;
        });
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AiGenerationCandidateRespDTO addRefined(Long taskId, Long materialId) {
        return withTaskLock(taskId, () -> {
            AiGenerationTaskDO task = validateTaskReady(taskId);
            List<AiGenerationCandidateDO> candidates = candidateMapper.selectListByTaskId(taskId);
            validateLegacy(candidates);
            MaterialDO material = materialMapper.selectById(materialId);
            if (material == null) {
                throw exception(MATERIAL_NOT_EXISTS);
            }
            validateMaterialType(task, material);

            AiGenerationCandidateDO existing = candidateMapper.selectByTaskAndSourceAndMaterial(
                    taskId, AiCandidateSourceEnum.REFINED.getSourceType(), materialId);
            if (existing == null) {
                AiGenerationCandidateDO refined = AiGenerationCandidateDO.builder()
                        .taskId(taskId)
                        .processId(task.getProcessId())
                        .nodeCode(task.getNodeCode())
                        .styleId(task.getStyleId() == null ? 0L : task.getStyleId())
                        .genType(task.getGenType())
                        .planId(task.getPlanId())
                        .planItemId(task.getPlanItemId())
                        .sourceType(AiCandidateSourceEnum.REFINED.getSourceType())
                        .materialId(materialId)
                        .fileUrl(StrUtil.nullToEmpty(material.getFileUrl()))
                        .name(StrUtil.blankToDefault(material.getName(), "refined-" + materialId))
                        .resolution(StrUtil.nullToEmpty(material.getResolution()))
                        .parentCandidateId(resolveParentCandidateId(candidates))
                        .selectStatus(AiCandidateSelectStatusEnum.CANDIDATE.getStatus())
                        .build();
                try {
                    candidateMapper.insert(refined);
                    existing = refined;
                } catch (DuplicateKeyException ex) {
                    existing = candidateMapper.selectByTaskAndSourceAndMaterial(
                            taskId, AiCandidateSourceEnum.REFINED.getSourceType(), materialId);
                    if (existing == null) {
                        throw ex;
                    }
                }
            }
            if (!AiCandidateSelectStatusEnum.SELECTED.getStatus().equals(existing.getSelectStatus())) {
                candidateMapper.clearSelected(taskId, existing.getId());
                if (!candidateMapper.markSelected(existing.getId(), currentUserId(), LocalDateTime.now())) {
                    throw exception(AI_CANDIDATE_STATUS_INVALID);
                }
            }
            List<AiGenerationCandidateDO> latest = candidateMapper.selectListByTaskId(taskId);
            writeBackSelected(task, latest);
            AiGenerationCandidateDO selected = findSelected(latest);
            return toResp(task, selected, indexById(latest));
        });
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean writeBack(Long taskId) {
        return withTaskLock(taskId, () -> {
            AiGenerationTaskDO task = validateTaskReady(taskId);
            List<AiGenerationCandidateDO> candidates = candidateMapper.selectListByTaskId(taskId);
            validateLegacy(candidates);
            writeBackSelected(task, candidates);
            return true;
        });
    }

    @Override
    public void recordGeneratedCandidates(AiGenerationTaskDO task, List<GeneratedResult> results) {
        if (CollUtil.isEmpty(results)) {
            return;
        }
        for (GeneratedResult result : results) {
            candidateMapper.insert(AiGenerationCandidateDO.builder()
                    .taskId(task.getId())
                    .processId(task.getProcessId())
                    .nodeCode(task.getNodeCode())
                    .styleId(task.getStyleId() == null ? 0L : task.getStyleId())
                    .genType(task.getGenType())
                    .planId(task.getPlanId())
                    .planItemId(task.getPlanItemId())
                    .sourceType(AiCandidateSourceEnum.GENERATED.getSourceType())
                    .materialId(result.materialId())
                    .fileUrl(StrUtil.nullToEmpty(result.fileUrl()))
                    .name(StrUtil.nullToEmpty(result.name()))
                    .resolution(StrUtil.nullToEmpty(result.resolution()))
                    .selectStatus(AiCandidateSelectStatusEnum.CANDIDATE.getStatus())
                    .build());
        }
    }

    private <T> T withTaskLock(Long taskId, java.util.function.Supplier<T> action) {
        RLock lock = redissonClient == null ? null : redissonClient.getLock(RESULT_LOCK_PREFIX + taskId);
        if (lock != null) {
            lock.lock();
        }
        try {
            return action.get();
        } finally {
            if (lock != null && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    private AiGenerationTaskDO validateTaskExists(Long taskId) {
        AiGenerationTaskDO task = taskId == null ? null : taskMapper.selectById(taskId);
        if (task == null) {
            throw exception(AI_TASK_NOT_EXISTS);
        }
        return task;
    }

    private AiGenerationTaskDO validateTaskReady(Long taskId) {
        AiGenerationTaskDO task = validateTaskExists(taskId);
        if (!AiGenerationStatusEnum.SUCCEEDED.getStatus().equals(task.getStatus())) {
            throw exception(AI_CANDIDATE_TASK_NOT_READY);
        }
        return task;
    }

    private void validateLegacy(List<AiGenerationCandidateDO> candidates) {
        if (CollUtil.isEmpty(candidates)) {
            throw exception(AI_CANDIDATE_LEGACY_TASK);
        }
    }

    private AiGenerationCandidateDO validateCandidateInTask(Long taskId, Long candidateId) {
        AiGenerationCandidateDO candidate = candidateId == null ? null : candidateMapper.selectById(candidateId);
        if (candidate == null) {
            throw exception(AI_CANDIDATE_NOT_FOUND);
        }
        if (!Objects.equals(candidate.getTaskId(), taskId)) {
            throw exception(AI_CANDIDATE_SCOPE_MISMATCH);
        }
        return candidate;
    }

    private void validateMaterialType(AiGenerationTaskDO task, MaterialDO material) {
        Integer expected = AiGenTypeEnum.VIDEO.getType().equals(task.getGenType())
                ? MaterialTypeEnum.VIDEO.getType() : MaterialTypeEnum.IMAGE.getType();
        if (!Objects.equals(expected, material.getMaterialType())) {
            throw exception(AI_CANDIDATE_MATERIAL_MISMATCH);
        }
    }

    private Long resolveParentCandidateId(List<AiGenerationCandidateDO> candidates) {
        AiGenerationCandidateDO selected = candidates.stream()
                .filter(c -> AiCandidateSelectStatusEnum.SELECTED.getStatus().equals(c.getSelectStatus()))
                .findFirst().orElse(null);
        if (selected != null) {
            if (AiCandidateSourceEnum.REFINED.getSourceType().equals(selected.getSourceType())
                    && selected.getParentCandidateId() != null) {
                return selected.getParentCandidateId();
            }
            if (AiCandidateSourceEnum.GENERATED.getSourceType().equals(selected.getSourceType())) {
                return selected.getId();
            }
        }
        for (int i = candidates.size() - 1; i >= 0; i--) {
            AiGenerationCandidateDO c = candidates.get(i);
            if (AiCandidateSourceEnum.GENERATED.getSourceType().equals(c.getSourceType())) {
                return c.getId();
            }
        }
        return null;
    }

    private void writeBackSelected(AiGenerationTaskDO task, List<AiGenerationCandidateDO> candidates) {
        AiGenerationCandidateDO selected = findSelected(candidates);
        if (selected == null) {
            throw exception(AI_CANDIDATE_NOT_SELECTED);
        }
        Map<Long, AiGenerationCandidateDO> byId = indexById(candidates);
        AiGenerationCandidateDO generated = resolveGenerated(selected, byId);
        List<Long> originalMaterialIds = task.getRefMaterialIds();
        Long generatedMaterialId = generated == null ? null : generated.getMaterialId();
        String generatedUrl = generated == null ? null : generated.getFileUrl();
        Long refinedMaterialId = null;
        String refinedUrl = null;
        if (AiCandidateSourceEnum.REFINED.getSourceType().equals(selected.getSourceType())) {
            refinedMaterialId = selected.getMaterialId();
            refinedUrl = selected.getFileUrl();
        }
        if (AiGenTypeEnum.VIDEO.getType().equals(task.getGenType())) {
            VideoAssetDTO asset = new VideoAssetDTO();
            asset.setMaterialId(selected.getMaterialId());
            asset.setUrl(selected.getFileUrl());
            asset.setName(selected.getName());
            asset.setResolution(StrUtil.nullToEmpty(selected.getResolution()));
            asset.setPlanItemId(task.getPlanItemId());
            asset.setTaskId(task.getId());
            asset.setCandidateId(selected.getId());
            asset.setSourceType(selected.getSourceType());
            asset.setOriginalMaterialIds(originalMaterialIds);
            asset.setGeneratedMaterialId(generatedMaterialId);
            asset.setGeneratedUrl(generatedUrl);
            asset.setRefinedMaterialId(refinedMaterialId);
            asset.setRefinedUrl(refinedUrl);
            nodeOutputService.upsertAiVideoOutput(task, List.of(asset));
        } else {
            ImageAssetDTO asset = new ImageAssetDTO();
            asset.setMaterialId(selected.getMaterialId());
            asset.setUrl(selected.getFileUrl());
            asset.setName(selected.getName());
            asset.setResolution(StrUtil.nullToEmpty(selected.getResolution()));
            asset.setPlanItemId(task.getPlanItemId());
            asset.setTaskId(task.getId());
            asset.setCandidateId(selected.getId());
            asset.setSourceType(selected.getSourceType());
            asset.setOriginalMaterialIds(originalMaterialIds);
            asset.setGeneratedMaterialId(generatedMaterialId);
            asset.setGeneratedUrl(generatedUrl);
            asset.setRefinedMaterialId(refinedMaterialId);
            asset.setRefinedUrl(refinedUrl);
            nodeOutputService.upsertAiOutput(task, List.of(asset));
        }
    }

    private AiGenerationCandidateDO resolveGenerated(AiGenerationCandidateDO selected,
                                                     Map<Long, AiGenerationCandidateDO> byId) {
        if (AiCandidateSourceEnum.GENERATED.getSourceType().equals(selected.getSourceType())) {
            return selected;
        }
        if (AiCandidateSourceEnum.REFINED.getSourceType().equals(selected.getSourceType())
                && selected.getParentCandidateId() != null) {
            return byId.get(selected.getParentCandidateId());
        }
        return null;
    }

    private AiGenerationCandidateDO findSelected(List<AiGenerationCandidateDO> candidates) {
        return candidates.stream()
                .filter(c -> AiCandidateSelectStatusEnum.SELECTED.getStatus().equals(c.getSelectStatus()))
                .findFirst().orElse(null);
    }

    private Map<Long, AiGenerationCandidateDO> indexById(List<AiGenerationCandidateDO> candidates) {
        return candidates.stream().collect(Collectors.toMap(AiGenerationCandidateDO::getId, Function.identity()));
    }

    private Long currentUserId() {
        Long userId = SecurityFrameworkUtils.getLoginUserId();
        return userId == null ? 0L : userId;
    }

    private List<AiGenerationCandidateRespDTO> toRespList(AiGenerationTaskDO task,
                                                         List<AiGenerationCandidateDO> candidates) {
        Map<Long, AiGenerationCandidateDO> byId = indexById(candidates);
        List<AiGenerationCandidateRespDTO> result = new ArrayList<>(candidates.size());
        for (AiGenerationCandidateDO candidate : candidates) {
            result.add(toResp(task, candidate, byId));
        }
        return result;
    }

    private AiGenerationCandidateRespDTO toResp(AiGenerationTaskDO task, AiGenerationCandidateDO c,
                                                 Map<Long, AiGenerationCandidateDO> byId) {
        AiGenerationCandidateRespDTO resp = new AiGenerationCandidateRespDTO();
        resp.setId(c.getId());
        resp.setTaskId(c.getTaskId());
        resp.setProcessId(c.getProcessId());
        resp.setNodeCode(c.getNodeCode());
        resp.setStyleId(c.getStyleId());
        resp.setGenType(c.getGenType());
        resp.setPlanId(c.getPlanId());
        resp.setPlanItemId(c.getPlanItemId());
        resp.setSourceType(c.getSourceType());
        resp.setMaterialId(c.getMaterialId());
        resp.setFileUrl(c.getFileUrl());
        resp.setName(c.getName());
        resp.setResolution(c.getResolution());
        resp.setParentCandidateId(c.getParentCandidateId());
        resp.setSelectStatus(c.getSelectStatus());
        resp.setSelectedBy(c.getSelectedBy());
        resp.setSelectedAt(c.getSelectedAt());
        resp.setCreateTime(c.getCreateTime());
        resp.setOriginalMaterialIds(task.getRefMaterialIds());
        AiGenerationCandidateDO generated = resolveGenerated(c, byId);
        if (generated != null) {
            resp.setGeneratedMaterialId(generated.getMaterialId());
            resp.setGeneratedUrl(generated.getFileUrl());
        }
        if (AiCandidateSourceEnum.REFINED.getSourceType().equals(c.getSourceType())) {
            resp.setRefinedMaterialId(c.getMaterialId());
            resp.setRefinedUrl(c.getFileUrl());
        }
        return resp;
    }

}
