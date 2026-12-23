package cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 样衣盘点明细 Response DTO")
@Data
public class SampleInventoryItemRespDTO {

    @Schema(description = "主键")
    private Long id;

    @Schema(description = "盘点单 ID")
    private Long inventoryId;

    @Schema(description = "样衣 ID")
    private Long sampleId;

    @Schema(description = "样衣编码")
    private String sampleCode;

    @Schema(description = "账面状态")
    private Integer expectedStatus;

    @Schema(description = "账面状态名称")
    private String expectedStatusName;

    @Schema(description = "账面仓位")
    private String expectedLocation;

    @Schema(description = "是否已盘")
    private Boolean scanned;

    @Schema(description = "实盘仓位")
    private String actualLocation;

    @Schema(description = "盘点人用户 ID")
    private Long scanOperatorId;

    @Schema(description = "盘点时间")
    private LocalDateTime scanTime;

    @Schema(description = "差异类型：NORMAL / LOCATION_DIFF / MISSING")
    private String diffType;

    @Schema(description = "差异名称")
    private String diffTypeName;

    @Schema(description = "备注")
    private String remark;

}
