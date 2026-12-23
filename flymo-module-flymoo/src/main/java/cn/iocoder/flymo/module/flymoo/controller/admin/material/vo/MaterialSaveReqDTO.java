package cn.iocoder.flymo.module.flymoo.controller.admin.material.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 素材保存 Request DTO")
@Data
public class MaterialSaveReqDTO {

    @Schema(description = "主键（空=新增）")
    private Long id;

    @Schema(description = "分类 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "分类不能为空")
    private Long categoryId;

    @Schema(description = "素材名称", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "素材名称不能为空")
    private String name;

    @Schema(description = "文件 URL", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "文件 URL 不能为空")
    private String fileUrl;

    @Schema(description = "分辨率")
    private String resolution;

    @Schema(description = "款号（服装类）")
    private String styleNo;

    @Schema(description = "颜色（服装类）")
    private String color;

    @Schema(description = "来源 1上传 2AI生成 3道具同步（缺省 1）")
    private Integer source = 1;

}