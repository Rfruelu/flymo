package cn.iocoder.flymo.module.flymoo.controller.admin.style.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 款式 Response DTO")
@Data
public class StyleRespDTO {

    @Schema(description = "款式 ID")
    private Long id;

    @Schema(description = "业务主表 id")
    private Long processId;

    @Schema(description = "款号")
    private String styleNo;

    @Schema(description = "款式名")
    private String styleName;

    @Schema(description = "颜色")
    private String color;

    @Schema(description = "排序")
    private Integer sort;

}