package cn.iocoder.flymo.module.flymoo.controller.admin.task.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 上新任务 Response DTO")
@Data
public class LaunchTaskRespDTO {

    @Schema(description = "任务 ID")
    private String taskId;

    @Schema(description = "业务主表 id")
    private Long processId;

    @Schema(description = "业务单号")
    private String businessKey;

    @Schema(description = "节点编码")
    private String nodeCode;

    @Schema(description = "节点名称")
    private String nodeName;

    @Schema(description = "开发年份")
    private String developYear;

    @Schema(description = "季节")
    private String season;

    @Schema(description = "主推平台")
    private String mainPlatform;

    @Schema(description = "是否重点款")
    private Boolean keyStyle;

    @Schema(description = "办理人用户 ID")
    private Long assigneeId;

    @Schema(description = "计划结束时间")
    private LocalDateTime planEndTime;

    @Schema(description = "是否逾期")
    private Boolean overdue;

    @Schema(description = "上新冻结标志")
    private Boolean frozen;

    @Schema(description = "任务创建时间")
    private LocalDateTime createTime;

}