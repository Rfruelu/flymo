package cn.iocoder.flymo.module.flymoo.controller.admin.material.vo;

import cn.iocoder.flymo.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 素材分页 Request DTO")
@Data
@EqualsAndHashCode(callSuper = true)
public class MaterialPageReqDTO extends PageParam {

    @Schema(description = "分类 ID")
    private Long categoryId;

    @Schema(description = "素材类型")
    private Integer materialType;

    @Schema(description = "名称（模糊）")
    private String name;

    @Schema(description = "款号")
    private String styleNo;

    @Schema(description = "颜色")
    private String color;

}