package cn.iocoder.flymo.module.flymoo.service.task.handler;

import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.CompleteTaskReqDTO;
import cn.iocoder.flymo.module.flymoo.enums.NodeCodeConstants;
import cn.iocoder.flymo.module.flymoo.enums.NodeDecisionConstants;
import org.flowable.task.api.Task;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

/**
 * 视频审核：通过时显式写全局 videoReviewApproved=true，保证上新冻结解锁即时生效（§5.5）。
 */
@Component
public class VideoReviewHandler extends AbstractReviewNodeHandler {

    @Override
    public Set<String> supportedNodeCodes() {
        return Set.of(NodeCodeConstants.VIDEO_REVIEW);
    }

    @Override
    public List<String> allowedDecisions(Task task) {
        return List.of(NodeDecisionConstants.APPROVE,
                NodeDecisionConstants.RETURN_VIDEO_PRODUCTION,
                NodeDecisionConstants.RETURN_VIDEO_SCRIPT_PRODUCTION);
    }

    @Override
    public NodeVariables buildVariables(Long userId, Task task, CompleteTaskReqDTO req) {
        NodeVariables vars = localDecision(task, req);
        if (NodeDecisionConstants.APPROVE.equals(req.getDecision())) {
            vars.global("videoReviewApproved", true);
        }
        return vars;
    }

}