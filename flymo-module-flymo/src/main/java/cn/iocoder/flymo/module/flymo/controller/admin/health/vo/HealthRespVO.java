package cn.iocoder.flymo.module.flymo.controller.admin.health.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Schema(description = "管理后台 - 飞牛服装健康检查 Response VO")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class HealthRespVO {

    @Schema(description = "状态", requiredMode = Schema.RequiredMode.REQUIRED, example = "UP")
    private String status;

}
