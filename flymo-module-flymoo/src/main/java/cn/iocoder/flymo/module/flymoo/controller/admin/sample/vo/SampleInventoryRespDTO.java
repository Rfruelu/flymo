package cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 样衣盘点单 Response DTO")
@Data
public class SampleInventoryRespDTO {

    @Schema(description = "主键")
    private Long id;

    @Schema(description = "盘点单号")
    private String inventoryNo;

    @Schema(description = "盘点仓位范围（空=全部）")
    private String scopeLocation;

    @Schema(description = "状态：10 进行中 20 已完成")
    private Integer status;

    @Schema(description = "状态名称")
    private String statusName;

    @Schema(description = "应盘项数")
    private Integer itemCount;

    @Schema(description = "已盘项数")
    private Integer scannedCount;

    @Schema(description = "差异项数")
    private Integer diffCount;

    @Schema(description = "创建人用户 ID")
    private Long operatorId;

    @Schema(description = "完成人用户 ID")
    private Long completedBy;

    @Schema(description = "完成时间")
    private LocalDateTime completedTime;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "盘点明细（仅详情接口返回）")
    private List<SampleInventoryItemRespDTO> items;

}
