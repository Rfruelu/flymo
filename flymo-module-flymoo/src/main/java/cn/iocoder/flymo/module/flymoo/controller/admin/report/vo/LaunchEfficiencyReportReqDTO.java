package cn.iocoder.flymo.module.flymoo.controller.admin.report.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

@Schema(description = "管理后台 - 上新效率日报查询 Request DTO")
@Data
public class LaunchEfficiencyReportReqDTO {

    @Schema(description = "报表日期（自然日，yyyy-MM-dd；空=当天）", example = "2026-12-18")
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate reportDate;

    @Schema(description = "业务单号（模糊）")
    private String businessKey;

    @Schema(description = "款号（模糊，忽略大小写）")
    private String styleNo;

    @Schema(description = "颜色（模糊，忽略大小写）")
    private String color;

}
