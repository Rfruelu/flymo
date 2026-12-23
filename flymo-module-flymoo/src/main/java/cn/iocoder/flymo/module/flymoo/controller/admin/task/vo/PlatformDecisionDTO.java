package cn.iocoder.flymo.module.flymoo.controller.admin.task.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 平台上新决定 DTO")
@Data
public class PlatformDecisionDTO {

    @Schema(description = "平台编码")
    private String platformCode;

    @Schema(description = "平台决定 APPROVE/RETURN")
    private String decision;

    @Schema(description = "是否驳回至搭配方案输出")
    private Boolean returnToStylingPlan = false;

}