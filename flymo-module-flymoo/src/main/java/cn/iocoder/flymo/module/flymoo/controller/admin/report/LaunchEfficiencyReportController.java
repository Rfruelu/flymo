package cn.iocoder.flymo.module.flymoo.controller.admin.report;

import cn.iocoder.flymo.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.flymo.framework.common.pojo.CommonResult;
import cn.iocoder.flymo.framework.common.util.http.HttpUtils;
import cn.iocoder.flymo.framework.excel.core.util.ExcelUtils;
import cn.iocoder.flymo.module.flymoo.controller.admin.report.vo.LaunchEfficiencyOverdueNodeDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.report.vo.LaunchEfficiencyReportExportVO;
import cn.iocoder.flymo.module.flymoo.controller.admin.report.vo.LaunchEfficiencyReportReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.report.vo.LaunchEfficiencyReportRespDTO;
import cn.iocoder.flymo.module.flymoo.service.report.LaunchEfficiencyReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static cn.iocoder.flymo.framework.apilog.core.enums.OperateTypeEnum.EXPORT;
import static cn.iocoder.flymo.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 上新效率日报")
@RestController
@RequestMapping("/flymoo/launch-efficiency-report")
@Validated
public class LaunchEfficiencyReportController {

    @Resource
    private LaunchEfficiencyReportService reportService;

    @GetMapping("/get")
    @Operation(summary = "获得上新效率日报")
    @PreAuthorize("@ss.hasPermission('flymoo:launch-efficiency-report:query')")
    public CommonResult<LaunchEfficiencyReportRespDTO> getReport(@Valid LaunchEfficiencyReportReqDTO req) {
        return success(reportService.getReport(req));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出上新效率日报 Excel")
    @PreAuthorize("@ss.hasPermission('flymoo:launch-efficiency-report:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportReportExcel(@Valid LaunchEfficiencyReportReqDTO req, HttpServletResponse response)
            throws IOException {
        LaunchEfficiencyReportRespDTO report = reportService.getReport(req);
        response.setHeader("Content-Disposition",
                "attachment;filename=" + HttpUtils.encodeUtf8("上新效率日报.xls"));
        response.setContentType("application/vnd.ms-excel;charset=UTF-8");
        ExcelUtils.write(response, "上新效率日报.xls", "数据", LaunchEfficiencyReportExportVO.class,
                buildExportRows(report));
    }

    private static List<LaunchEfficiencyReportExportVO> buildExportRows(LaunchEfficiencyReportRespDTO report) {
        List<LaunchEfficiencyReportExportVO> rows = new ArrayList<>();
        rows.add(row("报表日期", report.getReportDate() != null ? report.getReportDate().toString() : ""));
        rows.add(row("流程启动数", report.getStartedProcessCount()));
        rows.add(row("流程完成数", report.getCompletedProcessCount()));
        rows.add(row("款式数", report.getStyleCount()));
        rows.add(row("节点办理次数", report.getTaskRecordCount()));
        rows.add(row("办理人数", report.getOperatorCount()));
        rows.add(row("平均停留时长（分钟）", report.getAvgTransferMinutes()));
        rows.add(row("超期节点计划数", report.getOverdueNodeCount()));
        List<LaunchEfficiencyOverdueNodeDTO> overdueNodes = report.getOverdueNodes();
        if (overdueNodes != null) {
            for (int i = 0; i < overdueNodes.size(); i++) {
                LaunchEfficiencyOverdueNodeDTO node = overdueNodes.get(i);
                String prefix = "超期节点 TOP" + (i + 1);
                rows.add(row(prefix + " 节点编码", node.getNodeCode()));
                rows.add(row(prefix + " 逾期计划数", node.getOverdueCount()));
                rows.add(row(prefix + " 最长超期（分钟）", node.getMaxOverdueMinutes()));
            }
        }
        rows.add(row("AI 生成任务数", report.getAiTaskCount()));
        rows.add(row("AI 任务成功数", report.getAiSuccessCount()));
        rows.add(row("AI 任务失败数", report.getAiFailedCount()));
        rows.add(row("AI 任务结果未知数", report.getAiOutcomeUnknownCount()));
        rows.add(row("AI 任务已取消数", report.getAiCanceledCount()));
        rows.add(row("AI 任务进行中数", report.getAiRunningCount()));
        rows.add(row("AI 任务成功率（%）", report.getAiSuccessRate()));
        rows.add(row("AI 调用账本次数", report.getAiCallCount()));
        rows.add(row("AI 调用账本成功次数", report.getAiCallSuccessCount()));
        rows.add(row("AI 调用账本失败次数", report.getAiCallFailedCount()));
        rows.add(row("AI 调用账本结果未知次数", report.getAiCallOutcomeUnknownCount()));
        rows.add(row("AI 调用账本未完成次数", report.getAiCallStartedCount()));
        rows.add(row("样衣借出次数", report.getSampleBorrowCount()));
        rows.add(row("样衣归还次数", report.getSampleReturnCount()));
        rows.add(row("样衣退板次数", report.getSampleReturnBoardCount()));
        rows.add(row("样衣超期未还（当前）", report.getSampleOverdueCount()));
        rows.add(row("盘点完成数", report.getInventoryCompletedCount()));
        rows.add(row("盘点差异数", report.getInventoryDiffCount()));
        return rows;
    }

    private static LaunchEfficiencyReportExportVO row(String metric, Object value) {
        String text = value == null ? "" : String.valueOf(value);
        if (value instanceof java.math.BigDecimal decimal) {
            text = decimal.toPlainString();
        }
        return new LaunchEfficiencyReportExportVO(metric, text);
    }

}
