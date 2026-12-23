package cn.iocoder.flymo.module.flymoo.controller.admin.report.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
import org.apache.fesod.sheet.annotation.ExcelProperty;

@ExcelIgnoreUnannotated
@Data
@NoArgsConstructor
@AllArgsConstructor
public class LaunchEfficiencyReportExportVO {

    @ExcelProperty("指标")
    private String metric;

    @ExcelProperty("数值")
    private String value;

}
