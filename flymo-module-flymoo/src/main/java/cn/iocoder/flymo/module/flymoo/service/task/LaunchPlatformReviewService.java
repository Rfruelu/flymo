package cn.iocoder.flymo.module.flymoo.service.task;

import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.LaunchTargetDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.PlatformDecisionDTO;

import java.util.List;

/**
 * 上新平台审核结果 Service：按分支隔离落库（详设 §3.6 / §5.5）
 */
public interface LaunchPlatformReviewService {

    /**
     * TASK_CREATED 预建：每个平台目标一行，决定为空，截止时间取目标（详设 §5.10）
     */
    void prebuild(Long processId, String branchType, List<LaunchTargetDTO> targets);

    /**
     * 按唯一键（流程+分支+平台）幂等 upsert 平台决定，刷新意见与审核时间
     */
    void upsert(Long processId, String branchType, PlatformDecisionDTO decision, String comment);

    /**
     * 该分支全部平台 APPROVE 才 true（末平台聚合用）
     */
    boolean allApproved(Long processId, String branchType);

}