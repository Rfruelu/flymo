package cn.iocoder.flymo.module.flymoo.controller.admin.task.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 节点计划 Response DTO")
@Data
public class NodePlanRespDTO {

    @Schema(description = "业务主表 id")
    private Long processId;

    @Schema(description = "节点编码")
    private String nodeCode;

    @Schema(description = "计划开始时间")
    private LocalDateTime planStartTime;

    @Schema(description = "计划结束时间")
    private LocalDateTime planEndTime;

    @Schema(description = "计划耗时（分钟）")
    private Integer planDuration;

}