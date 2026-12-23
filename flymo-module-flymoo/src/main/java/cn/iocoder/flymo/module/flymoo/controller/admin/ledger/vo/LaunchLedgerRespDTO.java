package cn.iocoder.flymo.module.flymoo.controller.admin.ledger.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 款号全链路进度台账 Response DTO")
@Data
public class LaunchLedgerRespDTO {

    @Schema(description = "业务主表 id")
    private Long processId;

    @Schema(description = "业务单号")
    private String businessKey;

    @Schema(description = "开发年份")
    private String developYear;

    @Schema(description = "季节")
    private String season;

    @Schema(description = "主推平台")
    private String mainPlatform;

    @Schema(description = "是否重点款")
    private Boolean keyStyle;

    @Schema(description = "流程状态：10 RUNNING 20 COMPLETED 30 TERMINATED")
    private Integer processStatus;

    @Schema(description = "流程状态名称")
    private String processStatusName;

    @Schema(description = "流程创建时间")
    private LocalDateTime processCreateTime;

    @Schema(description = "款式 ID；0 = 流程尚未确认款式（占位行）")
    private Long styleId;

    @Schema(description = "款号")
    private String styleNo;

    @Schema(description = "款式名")
    private String styleName;

    @Schema(description = "颜色")
    private String color;

    @Schema(description = "款式排序")
    private Integer sort;

    @Schema(description = "主活动任务 ID（多任务时取最早创建）")
    private String currentTaskId;

    @Schema(description = "当前节点编码")
    private String currentNodeCode;

    @Schema(description = "当前节点名称")
    private String currentNodeName;

    @Schema(description = "当前责任人用户 ID")
    private Long assigneeId;

    @Schema(description = "当前节点停留时长（分钟，基于活动任务创建时间）")
    private Long stayMinutes;

    @Schema(description = "当前节点计划结束时间")
    private LocalDateTime planEndTime;

    @Schema(description = "当前节点是否逾期")
    private Boolean overdue;

    @Schema(description = "上新节点冻结标志（实时读 videoReviewApproved）")
    private Boolean frozen;

    @Schema(description = "全部活动任务")
    private List<LedgerActiveTaskDTO> activeTasks;

    @Schema(description = "外部单号（预留，仅展示不自动同步）")
    private String externalOrderNo;

    @Schema(description = "最近一次驳回信息")
    private LedgerRejectInfoDTO lastReject;

    @Schema(description = "款号+颜色在多个进行中流程重复")
    private Boolean conflict;

    @Schema(description = "冲突流程 ID 列表")
    private List<Long> conflictProcessIds;

    @Schema(description = "冲突业务单号列表")
    private List<String> conflictBusinessKeys;

    @Schema(description = "冲突提示文案")
    private String conflictMessage;

    @Schema(description = "关联 AI 任务数")
    private Integer aiTaskCount;

    @Schema(description = "关联 AI 进行中任务数（待提交/生成中）")
    private Integer aiRunningCount;

    @Schema(description = "关联 AI 失败/结果未知任务数")
    private Integer aiFailedCount;

    @Schema(description = "关联 AI 任务列表")
    private List<LedgerAiTaskDTO> aiTasks;

    @Schema(description = "节点输出条数（按款式）")
    private Integer outputCount;

}
