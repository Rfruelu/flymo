package cn.iocoder.flymo.module.flymoo.controller.admin.task.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 平台上新审核读模型 DTO")
@Data
public class PlatformReviewItemDTO {

    @Schema(description = "平台编码")
    private String platformCode;

    @Schema(description = "平台负责人用户 ID")
    private Long assigneeId;

    @Schema(description = "任务截止时间")
    private LocalDateTime deadline;

    @Schema(description = "平台决定：空=待办 / APPROVE / RETURN")
    private String decision;

    @Schema(description = "审核意见")
    private String comment;

    @Schema(description = "审核时间")
    private LocalDateTime reviewTime;

}