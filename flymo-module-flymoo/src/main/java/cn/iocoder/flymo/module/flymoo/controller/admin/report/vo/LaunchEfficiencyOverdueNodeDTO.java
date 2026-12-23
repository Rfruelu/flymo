package cn.iocoder.flymo.module.flymoo.controller.admin.report.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Schema(description = "管理后台 - 上新效率日报超期节点 TOP 项")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LaunchEfficiencyOverdueNodeDTO {

    @Schema(description = "节点编码")
    private String nodeCode;

    @Schema(description = "逾期节点计划数")
    private Long overdueCount;

    @Schema(description = "最长超期分钟数")
    private Long maxOverdueMinutes;

}
