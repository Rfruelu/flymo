package cn.iocoder.flymo.module.flymoo.dal.dataobject.task;

import cn.iocoder.flymo.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 上新平台审核结果表（主线/支线隔离，详设 §3.6）
 *
 * 唯一键 process_id + branch_type + platform_code，幂等 upsert；
 * 冻结标志不落库，由任务详情实时读流程变量 videoReviewApproved 计算
 */
@TableName("flymoo_launch_platform_review")
@Data
@EqualsAndHashCode(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LaunchPlatformReviewDO extends TenantBaseDO {

    @TableId
    private Long id;

    private Long processId;

    /**
     * 分支类型：MAIN 主线 / MANUAL_PAGE_BRANCH 手动支线（BranchTypeEnum）
     */
    private String branchType;

    private String platformCode;

    private Long assigneeId;

    /**
     * 任务截止时间（launchTarget.deadline）
     */
    private LocalDateTime deadline;

    /**
     * 平台决定：空=待办 / APPROVE / RETURN
     */
    private String decision;

    private String comment;

    private LocalDateTime reviewTime;

}