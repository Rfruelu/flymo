package cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 提示词 Response DTO")
@Data
public class PromptRespDTO {

    @Schema(description = "主键（版本行 ID）")
    private Long id;

    @Schema(description = "类别 ID")
    private Long categoryId;

    @Schema(description = "模板编码")
    private String templateCode;

    @Schema(description = "版本号")
    private Integer version;

    @Schema(description = "名称")
    private String name;

    @Schema(description = "系统提示词")
    private String systemPrompt;

    @Schema(description = "用户提示词")
    private String userPrompt;

    @Schema(description = "负面提示词")
    private String negativePrompt;

    @Schema(description = "变量定义")
    private List<PromptVariableDTO> variables;

    @Schema(description = "目标节点编码")
    private String targetNode;

    @Schema(description = "模型能力标签")
    private String modelCapability;

    @Schema(description = "描述")
    private String description;

    @Schema(description = "状态 0启用 1停用")
    private Integer status;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
