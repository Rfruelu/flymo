package cn.iocoder.flymo.module.flymoo.controller.admin.process.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 触发静物图补拍 Request DTO")
@Data
public class TriggerReshootReqDTO {
    @Schema(description = "业务主表 id", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "id 不能为空")
    private Long id;
    @Schema(description = "当前 AI 图片生成任务 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "taskId 不能为空")
    private String taskId;
    @Schema(description = "补拍办理人", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "补拍办理人不能为空")
    private String reshootAssignee;
}