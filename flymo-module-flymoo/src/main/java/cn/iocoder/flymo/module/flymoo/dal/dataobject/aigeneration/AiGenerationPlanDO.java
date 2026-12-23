package cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration;

import cn.iocoder.flymo.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationPlanMatrixDTO;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * AI 生成计划 DO：预览落计划，显式审批后审批时才创建任务与付费调用。
 */
@TableName(value = "flymoo_ai_generation_plan", autoResultMap = true)
@Data
@EqualsAndHashCode(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiGenerationPlanDO extends TenantBaseDO {

    public static final String STATUS_PENDING_APPROVAL = "PENDING_APPROVAL";
    public static final String STATUS_PENDING_SECONDARY_APPROVAL = "PENDING_SECONDARY_APPROVAL";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_CANCELED = "CANCELED";

    @TableId
    private Long id;

    private String requestId;

    private Long processId;

    private String nodeCode;

    private Long styleId;

    private Integer genType;

    private String status;

    private Long approvedBy;

    private LocalDateTime approvedAt;

    private Long secondaryApprovedBy;

    private LocalDateTime secondaryApprovedAt;

    private Integer itemCount;

    private Integer approvalThreshold;

    private Boolean requiresSecondaryApproval;

    @TableField(value = "matrix_config", typeHandler = JacksonTypeHandler.class)
    private AiGenerationPlanMatrixDTO matrix;

}
