package cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 退板销量规则 CSV 预览 Response DTO")
@Data
public class SampleSalesPreviewRespDTO {

    @Schema(description = "使用的销量阈值")
    private Integer salesThreshold;

    @Schema(description = "逐行判定结果")
    private List<Row> rows;

    @Schema(description = "管理后台 - 销量规则单行判定")
    @Data
    public static class Row {

        @Schema(description = "CSV 行号")
        private Integer lineNo;

        @Schema(description = "款号")
        private String styleNo;

        @Schema(description = "颜色")
        private String color;

        @Schema(description = "销量")
        private Integer sales;

        @Schema(description = "建议：RETURN_BOARD 退板 / KEEP 保留")
        private String suggestion;

        @Schema(description = "命中的样衣编码列表")
        private List<String> matchedSampleCodes;

    }

}
