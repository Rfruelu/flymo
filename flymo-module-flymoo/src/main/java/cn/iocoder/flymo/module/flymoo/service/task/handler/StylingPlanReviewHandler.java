package cn.iocoder.flymo.module.flymoo.service.task.handler;

import cn.hutool.core.convert.Convert;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.CompleteTaskReqDTO;
import cn.iocoder.flymo.module.flymoo.enums.NodeCodeConstants;
import cn.iocoder.flymo.module.flymoo.enums.NodeDecisionConstants;
import org.flowable.task.api.Task;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

/**
 * 搭配方案审核（顺序会签）：末人 = 当前审批人等于 stylingPlanReviewerIds 列表最后一个元素，
 * 仅末人写全局 stylingPlanReviewAllApproved（本轮全员 APPROVE 才 true，任一 RETURN 即 false）。
 */
@Component
public class StylingPlanReviewHandler extends AbstractReviewNodeHandler {

    private static final String REVIEWER_IDS = "stylingPlanReviewerIds";
    private static final String ALL_APPROVED = "stylingPlanReviewAllApproved";

    @Override
    public Set<String> supportedNodeCodes() {
        return Set.of(NodeCodeConstants.STYLING_PLAN_REVIEW);
    }

    @Override
    public List<String> allowedDecisions(Task task) {
        return List.of(NodeDecisionConstants.APPROVE, NodeDecisionConstants.RETURN_STYLING_PLAN_OUTPUT);
    }

    @Override
    public NodeVariables buildVariables(Long userId, Task task, CompleteTaskReqDTO req) {
        NodeVariables vars = localDecision(task, req);
        List<Long> reviewers = reviewerIds(task, REVIEWER_IDS);
        Long current = Convert.toLong(task.getAssignee());
        boolean last = !reviewers.isEmpty() && current != null
                && reviewers.get(reviewers.size() - 1).equals(current);
        if (last) {
            vars.global(ALL_APPROVED, currentRoundAllApproved(processId(task), task.getFormKey(), reviewers.size()));
        }
        return vars;
    }

}