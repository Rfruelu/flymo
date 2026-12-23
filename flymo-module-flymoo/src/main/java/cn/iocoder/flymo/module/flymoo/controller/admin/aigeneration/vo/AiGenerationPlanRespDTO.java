package cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - AI 生成计划 Response DTO")
@Data
public class AiGenerationPlanRespDTO {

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

    private AiGenerationPlanMatrixDTO matrix;

    private LocalDateTime createTime;

    private List<AiGenerationPlanItemRespDTO> items;

}
