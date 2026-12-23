package cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Schema(description = "管理后台 - 提示词模板变量定义")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PromptVariableDTO {

    @Schema(description = "变量名（占位符 {{name}}）", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "变量名不能为空")
    private String name;

    @Schema(description = "展示名称")
    private String label;

    @Schema(description = "是否必填")
    private Boolean required;

    @Schema(description = "默认值")
    private String defaultValue;

}
