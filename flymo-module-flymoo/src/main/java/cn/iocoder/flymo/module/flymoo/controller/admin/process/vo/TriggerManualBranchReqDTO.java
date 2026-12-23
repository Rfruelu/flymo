package cn.iocoder.flymo.module.flymoo.controller.admin.process.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 触发手动页面支线 Request DTO")
@Data
public class TriggerManualBranchReqDTO {
    @Schema(description = "业务主表 id", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "id 不能为空")
    private Long id;
    @Schema(description = "当前主线任务 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "taskId 不能为空")
    private String taskId;
    @Schema(description = "支线节点办理人", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "支线办理人不能为空")
    private Map<String, String> manualPageAssignees;
    @Schema(description = "支线页面审核人", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "支线审核人不能为空")
    private List<Long> manualPageReviewerIds;
    @Schema(description = "支线上新平台", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "支线上新平台不能为空")
    private List<LaunchTargetDTO> manualLaunchTargets;
}