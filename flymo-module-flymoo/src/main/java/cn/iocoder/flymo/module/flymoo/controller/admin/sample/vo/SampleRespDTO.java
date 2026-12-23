package cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 样衣 Response DTO")
@Data
public class SampleRespDTO {

    @Schema(description = "主键")
    private Long id;

    @Schema(description = "样衣编码")
    private String sampleCode;

    @Schema(description = "关联款式 ID")
    private Long styleId;

    @Schema(description = "款式所属流程 ID")
    private Long processId;

    @Schema(description = "款号")
    private String styleNo;

    @Schema(description = "款式名")
    private String styleName;

    @Schema(description = "颜色")
    private String color;

    @Schema(description = "状态：10 板房 20 拍摄 30 借出 40 归还 50 退板")
    private Integer status;

    @Schema(description = "状态名称")
    private String statusName;

    @Schema(description = "仓位编码")
    private String locationCode;

    @Schema(description = "借用人")
    private String borrower;

    @Schema(description = "预计归还时间")
    private LocalDateTime borrowDueTime;

    @Schema(description = "借出时间")
    private LocalDateTime borrowedAt;

    @Schema(description = "入库时间")
    private LocalDateTime inStockTime;

    @Schema(description = "是否超期未还")
    private Boolean overdue;

    @Schema(description = "超期天数（未超期为 0）")
    private Long overdueDays;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
