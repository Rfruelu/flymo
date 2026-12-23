package cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 样衣可选款式 Response DTO")
@Data
public class SampleStyleOptionRespDTO {

    @Schema(description = "款式 ID")
    private Long id;

    @Schema(description = "流程 ID")
    private Long processId;

    @Schema(description = "款号")
    private String styleNo;

    @Schema(description = "款式名")
    private String styleName;

    @Schema(description = "颜色")
    private String color;

}
