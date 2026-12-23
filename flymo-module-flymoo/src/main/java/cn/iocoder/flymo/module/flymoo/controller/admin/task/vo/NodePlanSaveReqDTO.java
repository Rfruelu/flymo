package cn.iocoder.flymo.module.flymoo.controller.admin.task.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 节点计划保存 Request DTO")
@Data
public class NodePlanSaveReqDTO {

    @Schema(description = "业务主表 id", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "processId 不能为空")
    private Long processId;

    @Schema(description = "节点计划列表", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "计划不能为空")
    @Valid
    private List<NodePlanItemDTO> plans;

    @Schema(description = "节点计划项 DTO")
    @Data
    public static class NodePlanItemDTO {

        @Schema(description = "节点编码", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "nodeCode 不能为空")
        private String nodeCode;

        @Schema(description = "计划开始时间")
        private LocalDateTime planStartTime;

        @Schema(description = "计划结束时间")
        private LocalDateTime planEndTime;

        @Schema(description = "计划耗时（分钟）")
        private Integer planDuration;

    }

}