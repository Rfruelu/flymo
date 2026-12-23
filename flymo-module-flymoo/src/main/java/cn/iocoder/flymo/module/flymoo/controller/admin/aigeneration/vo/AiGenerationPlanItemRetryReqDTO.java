package cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 生成计划条目选择性重跑 Request DTO")
@Data
public class AiGenerationPlanItemRetryReqDTO {

    @Schema(description = "计划项 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "planItemId 不能为空")
    private Long planItemId;

    @Schema(description = "结果未知任务：确认可能重复计费后重试")
    private Boolean confirmedUnknownBilling;

    @Schema(description = "结果未知任务：人工确认原因")
    private String confirmReason;

    @Schema(description = "已成功条目重跑：确认覆盖该条目既有产出")
    private Boolean confirmedOverwrite;

}
