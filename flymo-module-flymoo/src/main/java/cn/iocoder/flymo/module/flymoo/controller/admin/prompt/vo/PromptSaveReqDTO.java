package cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 提示词保存 Request DTO")
@Data
public class PromptSaveReqDTO {

    @Schema(description = "主键（空=新增；非空=基于该版本生成新版本）")
    private Long id;

    @Schema(description = "类别 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "类别不能为空")
    private Long categoryId;

    @Schema(description = "模板编码（新增必填；更新沿用原编码）")
    private String templateCode;

    @Schema(description = "名称", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "名称不能为空")
    private String name;

    @Schema(description = "系统提示词")
    private String systemPrompt;

    @Schema(description = "用户提示词")
    private String userPrompt;

    @Schema(description = "负面提示词")
    private String negativePrompt;

    @Schema(description = "变量定义")
    @Valid
    private List<PromptVariableDTO> variables;

    @Schema(description = "目标节点编码")
    private String targetNode;

    @Schema(description = "模型能力标签")
    private String modelCapability;

    @Schema(description = "描述")
    private String description;

    @Schema(description = "状态 0启用 1停用")
    private Integer status = 0;

}
