package cn.iocoder.flymo.module.flymoo.service.task.handler;

import cn.hutool.core.convert.Convert;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.CompleteTaskReqDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationCandidateDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationCandidateMapper;
import cn.iocoder.flymo.module.flymoo.enums.AiCandidateSelectStatusEnum;
import cn.iocoder.flymo.module.flymoo.enums.NodeCodeConstants;
import cn.iocoder.flymo.module.flymoo.enums.NodeDecisionConstants;
import jakarta.annotation.Resource;
import org.flowable.engine.RuntimeService;
import org.flowable.task.api.Task;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.flymo.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_CANDIDATE_NOT_SELECTED;

/**
 * AI 生成节点处理器（031）：在默认决定校验基础上，APPROVE 前要求每个生成分组的最新任务已选用候选结果；
 * 历史任务无候选记录时放行（旧任务兼容）。
 */
@Component
public class AiGenerationNodeHandler extends DefaultNodeHandler {

    private static final Set<String> AI_GENERATION_NODES = Set.of(
            NodeCodeConstants.STILL_IMAGE_COLOR_CORRECTION,
            NodeCodeConstants.IMAGE_GENERATION,
            NodeCodeConstants.STILL_PHOTO_RESHOOT,
            NodeCodeConstants.IMAGE_GENERATION_AFTER_L1,
            NodeCodeConstants.VIDEO_PRODUCTION);

    @Resource
    private AiGenerationCandidateMapper candidateMapper;

    @Resource
    private RuntimeService runtimeService;

    @Override
    public Set<String> supportedNodeCodes() {
        return AI_GENERATION_NODES;
    }

    @Override
    public void validate(Long userId, Task task, CompleteTaskReqDTO req) {
        super.validate(userId, task, req);
        if (!NodeDecisionConstants.APPROVE.equals(req.getDecision())) {
            return;
        }
        Long processId = Convert.toLong(runtimeService.getVariable(
                task.getProcessInstanceId(), NodeCodeConstants.VAR_PROCESS_ID));
        if (processId == null) {
            return;
        }
        String nodeCode = StrUtil.blankToDefault(task.getFormKey(), task.getTaskDefinitionKey());
        List<AiGenerationCandidateDO> candidates = candidateMapper.selectListByProcessAndNode(processId, nodeCode);
        if (candidates.isEmpty()) {
            return;
        }
        Map<String, List<AiGenerationCandidateDO>> groups = new LinkedHashMap<>();
        for (AiGenerationCandidateDO candidate : candidates) {
            String key = groupKey(candidate);
            groups.computeIfAbsent(key, k -> new java.util.ArrayList<>()).add(candidate);
        }
        for (List<AiGenerationCandidateDO> group : groups.values()) {
            if (!latestTaskSelected(group)) {
                throw exception(AI_CANDIDATE_NOT_SELECTED);
            }
        }
    }

    private String groupKey(AiGenerationCandidateDO candidate) {
        if (candidate.getPlanId() != null || candidate.getPlanItemId() != null) {
            return "P:" + candidate.getPlanItemId();
        }
        return "S:" + (candidate.getStyleId() == null ? 0L : candidate.getStyleId());
    }

    /**
     * 同分组仅校验最新任务的候选是否已选用：旧批次已选用不能替代新生成批次的选用。
     */
    private boolean latestTaskSelected(List<AiGenerationCandidateDO> group) {
        Long latestTaskId = null;
        for (AiGenerationCandidateDO candidate : group) {
            if (candidate.getTaskId() != null && (latestTaskId == null || candidate.getTaskId() > latestTaskId)) {
                latestTaskId = candidate.getTaskId();
            }
        }
        if (latestTaskId == null) {
            return true;
        }
        for (AiGenerationCandidateDO candidate : group) {
            if (Objects.equals(latestTaskId, candidate.getTaskId())
                    && AiCandidateSelectStatusEnum.SELECTED.getStatus().equals(candidate.getSelectStatus())) {
                return true;
            }
        }
        return false;
    }

}
