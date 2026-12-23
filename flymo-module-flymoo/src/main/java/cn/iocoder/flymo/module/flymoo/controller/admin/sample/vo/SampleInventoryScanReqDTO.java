package cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 样衣盘点录入 Request DTO（编码输入，不接扫码硬件）")
@Data
public class SampleInventoryScanReqDTO {

    @Schema(description = "盘点单 ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "盘点单 ID 不能为空")
    private Long inventoryId;

    @Schema(description = "样衣编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "SY-001")
    @NotBlank(message = "样衣编码不能为空")
    private String sampleCode;

    @Schema(description = "实盘仓位（空=与账面仓位一致）", example = "A-01")
    @Size(max = 64, message = "仓位编码长度不能超过 64")
    private String actualLocation;

    @Schema(description = "备注")
    @Size(max = 512, message = "备注长度不能超过 512")
    private String remark;

}
