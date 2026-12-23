package cn.iocoder.flymo.module.flymoo.controller.admin.material.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 素材 Response DTO")
@Data
public class MaterialRespDTO {

    @Schema(description = "主键")
    private Long id;

    @Schema(description = "分类 ID")
    private Long categoryId;

    @Schema(description = "素材类型")
    private Integer materialType;

    @Schema(description = "名称")
    private String name;

    @Schema(description = "文件 URL")
    private String fileUrl;

    @Schema(description = "分辨率")
    private String resolution;

    @Schema(description = "来源")
    private Integer source;

    @Schema(description = "款号")
    private String styleNo;

    @Schema(description = "颜色")
    private String color;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}