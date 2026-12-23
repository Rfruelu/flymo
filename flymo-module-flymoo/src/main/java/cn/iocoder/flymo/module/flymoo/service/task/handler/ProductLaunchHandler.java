package cn.iocoder.flymo.module.flymoo.service.task.handler;

import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.CompleteTaskReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.PlatformDecisionDTO;
import cn.iocoder.flymo.module.flymoo.enums.BranchTypeEnum;
import cn.iocoder.flymo.module.flymoo.enums.NodeCodeConstants;
import cn.iocoder.flymo.module.flymoo.enums.NodeDecisionConstants;
import cn.iocoder.flymo.module.flymoo.service.task.LaunchPlatformReviewService;
import jakarta.annotation.Resource;
import org.flowable.task.api.Task;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

import static cn.iocoder.flymo.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.TASK_FROZEN;

/**
 * 平台上新多实例处理器（详设 §5.5）：按平台 upsert 决定（分支隔离），
 * 末平台（活跃任务数==1）写聚合变量；视频未审通过时冻结，禁止 APPROVE、仅允许 RETURN 类操作。
 */
@Component
public class ProductLaunchHandler extends AbstractReviewNodeHandler {

    @Resource
    private LaunchPlatformReviewService platformReviewService;

    @Override
    public Set<String> supportedNodeCodes() {
        return Set.of(NodeCodeConstants.PRODUCT_LAUNCH, NodeCodeConstants.MANUAL_PRODUCT_LAUNCH);
    }

    @Override
    public List<String> allowedDecisions(Task task) {
        return List.of(NodeDecisionConstants.APPROVE, NodeDecisionConstants.RETURN);
    }

    @Override
    public void validate(Long userId, Task task, CompleteTaskReqDTO req) {
        super.validate(userId, task, req);
        boolean videoApproved = Boolean.TRUE.equals(runtimeService.getVariable(
                task.getProcessInstanceId(), "videoReviewApproved"));
        PlatformDecisionDTO pd = req.getPlatformDecision();
        String decision = pd != null ? pd.getDecision() : req.getDecision();
        // 冻结期禁止 APPROVE（仅允许 RETURN 类操作）；视频通过后原任务即时解锁，无需重建
        if (!videoApproved && NodeDecisionConstants.APPROVE.equals(decision)) {
            throw exception(TASK_FROZEN);
        }
    }

    @Override
    public NodeVariables buildVariables(Long userId, Task task, CompleteTaskReqDTO req) {
        boolean manual = NodeCodeConstants.MANUAL_PRODUCT_LAUNCH.equals(task.getFormKey());
        String branch = manual ? BranchTypeEnum.MANUAL_PAGE_BRANCH.getType() : BranchTypeEnum.MAIN.getType();
        PlatformDecisionDTO pd = req.getPlatformDecision();
        Long processId = processId(task);
        platformReviewService.upsert(processId, branch, pd, req.getComment());
        NodeVariables vars = new NodeVariables();
        if (activeTaskCount(task) == 1) { // 末平台：聚合该分支全部平台决定
            vars.global(manual ? "manualProductLaunchAllApproved" : "productLaunchAllApproved",
                    platformReviewService.allApproved(processId, branch));
        }
        if (pd != null && Boolean.TRUE.equals(pd.getReturnToStylingPlan())) {
            // BPMN completionCondition 读该全局变量提前结束多实例
            vars.global("productLaunchReturnToStylingPlan", true);
        }
        vars.local("productLaunchDecision", pd == null ? req.getDecision() : pd.getDecision());
        return vars;
    }

}