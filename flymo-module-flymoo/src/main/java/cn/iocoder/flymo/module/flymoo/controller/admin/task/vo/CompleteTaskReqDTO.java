package cn.iocoder.flymo.module.flymoo.controller.admin.task.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 完成上新任务 Request DTO")
@Data
public class CompleteTaskReqDTO {

    @Schema(description = "任务 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "taskId 不能为空")
    private String taskId;

    @Schema(description = "决定值", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "decision 不能为空")
    private String decision;

    @Schema(description = "审核意见")
    private String comment;

    @Schema(description = "formcreate 表单数据")
    private Map<String, Object> formData;

    @Schema(description = "组件输出列表")
    private List<NodeOutputItemDTO> outputs;

    @Schema(description = "整改路线（搭配方案输出节点）")
    private String pageReworkRoute;

    @Schema(description = "上新节点按平台决定")
    private PlatformDecisionDTO platformDecision;

}