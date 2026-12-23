package cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 样衣盘点完成 Request DTO")
@Data
public class SampleInventoryCompleteReqDTO {

    @Schema(description = "盘点单 ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "盘点单 ID 不能为空")
    private Long inventoryId;

}
