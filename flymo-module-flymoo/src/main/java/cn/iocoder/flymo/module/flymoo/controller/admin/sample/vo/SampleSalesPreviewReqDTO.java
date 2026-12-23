package cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Schema(description = "管理后台 - 退板销量规则 CSV 预览 Request DTO")
@Data
public class SampleSalesPreviewReqDTO {

    @Schema(description = "CSV 内容，每行 styleNo,color,sales（可含表头 styleNo,color,sales）",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "styleNo,color,sales\nS001,红色,10")
    @NotBlank(message = "CSV 内容不能为空")
    private String csvContent;

    @Schema(description = "销量阈值（低于该值建议退板；空=取配置默认值）", example = "50")
    private Integer salesThreshold;

}
