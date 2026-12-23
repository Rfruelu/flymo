package cn.iocoder.flymo.module.flymoo.controller.admin.ledger.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 台账当前活动任务 DTO")
@Data
public class LedgerActiveTaskDTO {

    @Schema(description = "Flowable 任务 ID")
    private String taskId;

    @Schema(description = "节点编码（formKey）")
    private String nodeCode;

    @Schema(description = "节点名称")
    private String nodeName;

    @Schema(description = "办理人用户 ID")
    private Long assigneeId;

    @Schema(description = "任务创建时间")
    private LocalDateTime createTime;

    @Schema(description = "计划结束时间")
    private LocalDateTime planEndTime;

    @Schema(description = "是否逾期")
    private Boolean overdue;

    @Schema(description = "停留时长（分钟）")
    private Long stayMinutes;

    @Schema(description = "该节点是否冻结（上新节点未通过视频审核）")
    private Boolean frozen;

}
