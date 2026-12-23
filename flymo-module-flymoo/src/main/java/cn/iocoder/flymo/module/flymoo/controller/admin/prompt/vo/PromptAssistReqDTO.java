package cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - AI 提示词辅助扩写 Request DTO")
@Data
public class PromptAssistReqDTO {

    @Schema(description = "请求 ID（幂等键，空则服务端生成）")
    @Size(max = 64, message = "请求编号长度不能超过 64")
    private String requestId;

    @Schema(description = "对话模型编号（空则使用默认对话模型）")
    private Long chatModelId;

    @Schema(description = "中文需求描述", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "中文需求不能为空")
    @Size(max = 2000, message = "中文需求长度不能超过 2000")
    private String requirement;

    @Schema(description = "视觉需求补充（选填）")
    @Size(max = 4000, message = "视觉需求长度不能超过 4000")
    private String visualRequirement;

    @Schema(description = "当前人工提示词（失败时作为兜底原文）")
    @Size(max = 4000, message = "原提示词长度不能超过 4000")
    private String originalPrompt;

}
