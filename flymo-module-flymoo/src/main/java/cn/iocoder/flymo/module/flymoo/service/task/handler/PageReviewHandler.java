package cn.iocoder.flymo.module.flymoo.service.task.handler;

import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.CompleteTaskReqDTO;
import cn.iocoder.flymo.module.flymoo.enums.NodeCodeConstants;
import cn.iocoder.flymo.module.flymoo.enums.NodeDecisionConstants;
import org.flowable.task.api.Task;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

/**
 * 页面审核（并行会签）：末人 = 同节点活跃任务数（含当前）== 1，
 * 仅末人写全局 pageReviewAllApproved / manualPageReviewAllApproved（本轮全员 APPROVE 才 true）。
 */
@Component
public class PageReviewHandler extends AbstractReviewNodeHandler {

    @Override
    public Set<String> supportedNodeCodes() {
        return Set.of(NodeCodeConstants.PAGE_REVIEW, NodeCodeConstants.MANUAL_PAGE_REVIEW);
    }

    @Override
    public List<String> allowedDecisions(Task task) {
        boolean manual = NodeCodeConstants.MANUAL_PAGE_REVIEW.equals(task.getFormKey());
        return List.of(NodeDecisionConstants.APPROVE,
                manual ? NodeDecisionConstants.RETURN_MANUAL_PAGE_PRODUCTION_ASSIGN
                        : NodeDecisionConstants.RETURN_PAGE_PRODUCTION_ASSIGN,
                NodeDecisionConstants.RETURN_STYLING_PLAN_OUTPUT);
    }

    @Override
    public NodeVariables buildVariables(Long userId, Task task, CompleteTaskReqDTO req) {
        NodeVariables vars = localDecision(task, req);
        if (activeTaskCount(task) == 1) {
            boolean manual = NodeCodeConstants.MANUAL_PAGE_REVIEW.equals(task.getFormKey());
            List<Long> reviewers = reviewerIds(task, manual ? "manualPageReviewerIds" : "pageReviewerIds");
            vars.global(manual ? "manualPageReviewAllApproved" : "pageReviewAllApproved",
                    currentRoundAllApproved(processId(task), task.getFormKey(), reviewers.size()));
        }
        return vars;
    }

}