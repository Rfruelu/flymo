package cn.iocoder.flymo.module.flymoo.service.task.handler;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.CompleteTaskReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.NodeOutputItemDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchNodeOutputDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchNodeOutputMapper;
import cn.iocoder.flymo.module.flymoo.enums.NodeDecisionConstants;
import jakarta.annotation.Resource;
import org.flowable.task.api.Task;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

import static cn.iocoder.flymo.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.TASK_DECISION_INVALID;

/**
 * 默认节点处理器：校验决定合法集合，写 {taskDefinitionKey}Decision 本地变量。
 *
 * 合法决定集合简化为 APPROVE + 全部 RETURN_*，
 * 会签/多实例/冻结等特殊校验由后续 ticket 的专属处理器覆盖。
 */
@Component
public class DefaultNodeHandler implements NodeHandler {

    @Resource
    private LaunchNodeOutputMapper nodeOutputMapper;

    private static final List<String> ALLOWED_DECISIONS = List.of(
            NodeDecisionConstants.APPROVE,
            NodeDecisionConstants.RETURN_SAMPLE_DELIVERY,
            NodeDecisionConstants.RETURN_CONFIRM_SAMPLE,
            NodeDecisionConstants.RETURN_STILL_IMAGE_COLOR_CORRECTION_ASSIGN,
            NodeDecisionConstants.RETURN_STILL_IMAGE_COLOR_CORRECTION,
            NodeDecisionConstants.RETURN_COPY_OUTPUT,
            NodeDecisionConstants.RETURN_STYLING_PLAN_REVIEW,
            NodeDecisionConstants.RETURN_IMAGE_GENERATION_ASSIGN,
            NodeDecisionConstants.RETURN_IMAGE_GENERATION,
            NodeDecisionConstants.RETURN_IMAGE_REVIEW_L1,
            NodeDecisionConstants.RETURN_RETOUCH_ASSIGN,
            NodeDecisionConstants.RETURN_RETOUCH,
            NodeDecisionConstants.RETURN_RETOUCH_REVIEW,
            NodeDecisionConstants.RETURN_STILL_IMAGE_RETOUCH_ASSIGN,
            NodeDecisionConstants.RETURN_STILL_IMAGE_RETOUCH,
            NodeDecisionConstants.RETURN_VIDEO_SCRIPT_PRODUCTION,
            NodeDecisionConstants.RETURN_VIDEO_PRODUCTION,
            NodeDecisionConstants.RETURN_PAGE_PRODUCTION_ASSIGN,
            NodeDecisionConstants.RETURN_STYLING_PLAN_OUTPUT,
            NodeDecisionConstants.RETURN_PAGE_REVIEW,
            NodeDecisionConstants.RETURN_MANUAL_PAGE_PRODUCTION_ASSIGN,
            NodeDecisionConstants.RETURN_MANUAL_PAGE_REVIEW);

    @Override
    public Set<String> supportedNodeCodes() {
        return Set.of();
    }

    @Override
    public List<String> allowedDecisions(Task task) {
        return ALLOWED_DECISIONS;
    }

    @Override
    public void validate(Long userId, Task task, CompleteTaskReqDTO req) {
        if (!ALLOWED_DECISIONS.contains(req.getDecision())) {
            throw exception(TASK_DECISION_INVALID);
        }
    }

    @Override
    public void persistOutputs(Long processId, Task task, CompleteTaskReqDTO req) {
        if (CollUtil.isEmpty(req.getOutputs())) {
            return;
        }
        for (NodeOutputItemDTO item : req.getOutputs()) {
            nodeOutputMapper.upsert(LaunchNodeOutputDO.builder()
                    .processId(processId)
                    .nodeCode(task.getFormKey())
                    .styleId(item.getStyleId() != null ? item.getStyleId() : 0L)
                    .outputCode(item.getOutputCode())
                    .dataType(item.getDataType() != null ? item.getDataType() : "")
                    .content(item.getContent())
                    .taskId(task.getId())
                    .build());
        }
    }

    @Override
    public NodeVariables buildVariables(Long userId, Task task, CompleteTaskReqDTO req) {
        return new NodeVariables().local(
                task.getTaskDefinitionKey() + NodeDecisionConstants.DECISION_SUFFIX, req.getDecision());
    }

}