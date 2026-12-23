package cn.iocoder.flymo.module.flymoo.controller.admin.material.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 素材分类保存 Request DTO")
@Data
public class MaterialCategorySaveReqDTO {

    @Schema(description = "主键（空=新增）")
    private Long id;

    @Schema(description = "分类名称", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "分类名称不能为空")
    private String name;

    @Schema(description = "素材类型 1图片 2视频", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "素材类型不能为空")
    private Integer type;

    @Schema(description = "排序")
    private Integer sort = 0;

    @Schema(description = "状态 0启用 1停用")
    private Integer status = 0;

}