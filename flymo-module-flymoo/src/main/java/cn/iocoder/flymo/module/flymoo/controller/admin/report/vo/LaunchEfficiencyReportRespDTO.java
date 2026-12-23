package cn.iocoder.flymo.module.flymoo.controller.admin.report.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Schema(description = "管理后台 - 上新效率日报 Response DTO")
@Data
public class LaunchEfficiencyReportRespDTO {

    @Schema(description = "报表日期（自然日）")
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate reportDate;

    // ===== 流程与节点（自然日事件时间） =====

    @Schema(description = "当日启动流程数")
    private Long startedProcessCount;

    @Schema(description = "当日完成流程数（status=20 且 updateTime 落在当日）")
    private Long completedProcessCount;

    @Schema(description = "款式数（按筛选口径）")
    private Long styleCount;

    @Schema(description = "当日节点办理次数")
    private Long taskRecordCount;

    @Schema(description = "当日节点办理人数（去重 operatorId）")
    private Long operatorCount;

    @Schema(description = "平均停留时长（分钟）：同流程当日相邻两条办理记录的间隔均值")
    private BigDecimal avgTransferMinutes;

    @Schema(description = "超期节点计划数（planEndTime < min(当日结束, now)）")
    private Long overdueNodeCount;

    @Schema(description = "超期节点 TOP 10（按逾期计划数、最长超期分钟倒序）")
    private List<LaunchEfficiencyOverdueNodeDTO> overdueNodes;

    // ===== AI 产出（自然日创建的任务/调用） =====

    @Schema(description = "当日创建 AI 生成任务数")
    private Long aiTaskCount;

    @Schema(description = "当日创建任务中已成功数（status=30）")
    private Long aiSuccessCount;

    @Schema(description = "当日创建任务中已失败数（status=40）")
    private Long aiFailedCount;

    @Schema(description = "当日创建任务中结果未知数（status=60）")
    private Long aiOutcomeUnknownCount;

    @Schema(description = "当日创建任务中已取消数（status=50）")
    private Long aiCanceledCount;

    @Schema(description = "当日创建任务中未完成数（PENDING/RUNNING）")
    private Long aiRunningCount;

    @Schema(description = "任务成功率（%）= 成功数 / 任务总数 × 100，保留 1 位小数")
    private BigDecimal aiSuccessRate;

    @Schema(description = "当日 AI 调用账本调用次数（按 taskId 归属筛选流程，taskId 为空的调用不计）")
    private Long aiCallCount;

    @Schema(description = "当日调用账本成功次数（SUCCEEDED）")
    private Long aiCallSuccessCount;

    @Schema(description = "当日调用账本失败次数（FAILED）")
    private Long aiCallFailedCount;

    @Schema(description = "当日调用账本结果未知次数（OUTCOME_UNKNOWN）")
    private Long aiCallOutcomeUnknownCount;

    @Schema(description = "当日调用账本未完成次数（STARTED）")
    private Long aiCallStartedCount;

    // ===== 样衣（自然日流水；超期未还为当前快照） =====

    @Schema(description = "当日样衣借出次数")
    private Long sampleBorrowCount;

    @Schema(description = "当日样衣归还次数")
    private Long sampleReturnCount;

    @Schema(description = "当日样衣退板次数")
    private Long sampleReturnBoardCount;

    @Schema(description = "当前超期未还样衣数（status=30 且 borrowDueTime < now 快照）")
    private Long sampleOverdueCount;

    @Schema(description = "当日完成盘点单数")
    private Long inventoryCompletedCount;

    @Schema(description = "当日完成盘点单差异明细数（diffType=LOCATION_DIFF/MISSING）")
    private Long inventoryDiffCount;

}
