package cn.iocoder.flymo.module.flymoo.controller.admin.material.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 素材分类 Response DTO")
@Data
public class MaterialCategoryRespDTO {

    @Schema(description = "主键")
    private Long id;

    @Schema(description = "分类名称")
    private String name;

    @Schema(description = "素材类型 1图片 2视频")
    private Integer type;

    @Schema(description = "排序")
    private Integer sort;

    @Schema(description = "状态 0启用 1停用")
    private Integer status;

}