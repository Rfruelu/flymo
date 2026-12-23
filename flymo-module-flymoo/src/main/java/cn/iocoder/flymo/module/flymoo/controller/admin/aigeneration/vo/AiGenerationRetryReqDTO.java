package cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - AI 生成重试 Request DTO")
@Data
public class AiGenerationRetryReqDTO {

    @Schema(description = "任务 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "id 不能为空")
    private Long id;

    @Schema(description = "换用的模型 ID（可选）")
    private Long modelId;

    @Schema(description = "结果未知任务：确认可能重复计费后重试")
    private Boolean confirmedUnknownBilling;

    @Schema(description = "结果未知任务：人工确认原因（必填）")
    private String confirmReason;

}