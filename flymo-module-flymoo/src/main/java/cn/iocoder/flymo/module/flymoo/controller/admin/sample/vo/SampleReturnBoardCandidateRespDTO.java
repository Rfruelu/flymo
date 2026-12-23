package cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 退板候选（日期规则） Response DTO")
@Data
public class SampleReturnBoardCandidateRespDTO {

    @Schema(description = "样衣 ID")
    private Long sampleId;

    @Schema(description = "样衣编码")
    private String sampleCode;

    @Schema(description = "款号")
    private String styleNo;

    @Schema(description = "颜色")
    private String color;

    @Schema(description = "状态")
    private Integer status;

    @Schema(description = "状态名称")
    private String statusName;

    @Schema(description = "仓位编码")
    private String locationCode;

    @Schema(description = "入库时间")
    private LocalDateTime inStockTime;

    @Schema(description = "在库天数")
    private Long daysInStock;

    @Schema(description = "原因")
    private String reason;

}
