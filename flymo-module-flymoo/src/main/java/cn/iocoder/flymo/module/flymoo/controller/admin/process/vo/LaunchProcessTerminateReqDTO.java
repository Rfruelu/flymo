package cn.iocoder.flymo.module.flymoo.controller.admin.process.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 终止上新流程 Request DTO")
@Data
public class LaunchProcessTerminateReqDTO {
    @Schema(description = "业务主表 id", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "id 不能为空")
    private Long id;
    @Schema(description = "终止原因", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "终止原因不能为空")
    private String terminationReason;
}