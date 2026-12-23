package cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - AI 提示词辅助扩写 Response DTO")
@Data
public class PromptAssistRespDTO {

    @Schema(description = "是否已降级（超时/失败回退原文）")
    private Boolean degraded;

    @Schema(description = "状态：SUCCEEDED / DEGRADED")
    private String status;

    @Schema(description = "提示信息")
    private String message;

    @Schema(description = "建议提示词（可编辑，由人工确认后使用）")
    private String prompt;

    @Schema(description = "建议负面词")
    private String negativePrompt;

    @Schema(description = "主体")
    private String subject;

    @Schema(description = "颜色")
    private String color;

    @Schema(description = "面料")
    private String fabric;

    @Schema(description = "场景")
    private String scene;

    @Schema(description = "光线")
    private String light;

    @Schema(description = "构图")
    private String composition;

    @Schema(description = "动作")
    private String action;

    @Schema(description = "原始需求（兜底原文）")
    private String rawRequirement;

    @Schema(description = "账本调用编号（未成功入账时为空）")
    private Long callId;

}
