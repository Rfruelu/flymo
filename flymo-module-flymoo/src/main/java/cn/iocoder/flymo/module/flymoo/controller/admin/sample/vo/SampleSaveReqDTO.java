package cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 样衣保存 Request DTO")
@Data
public class SampleSaveReqDTO {

    @Schema(description = "主键（空=新增）")
    private Long id;

    @Schema(description = "样衣编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "SY-001")
    @NotBlank(message = "样衣编码不能为空")
    @Size(max = 64, message = "样衣编码长度不能超过 64")
    private String sampleCode;

    @Schema(description = "关联款式 ID（flymoo_launch_style.id）", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "关联款式不能为空")
    private Long styleId;

    @Schema(description = "仓位编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "A-01")
    @NotBlank(message = "仓位编码不能为空")
    @Size(max = 64, message = "仓位编码长度不能超过 64")
    private String locationCode;

    @Schema(description = "款号（可选，传入时须与关联款式一致）", example = "S001")
    private String styleNo;

    @Schema(description = "颜色（可选，传入时须与关联款式一致）", example = "红色")
    private String color;

    @Schema(description = "备注")
    @Size(max = 512, message = "备注长度不能超过 512")
    private String remark;

}
