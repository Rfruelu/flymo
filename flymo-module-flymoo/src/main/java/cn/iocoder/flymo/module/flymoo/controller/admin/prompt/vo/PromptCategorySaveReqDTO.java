package cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Schema(description = "管理后台 - 提示词类别保存 Request DTO")
@Data
public class PromptCategorySaveReqDTO {

    @Schema(description = "主键（空=新增）")
    private Long id;

    @Schema(description = "类别名称", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "类别名称不能为空")
    private String name;

    @Schema(description = "描述")
    private String description;

}