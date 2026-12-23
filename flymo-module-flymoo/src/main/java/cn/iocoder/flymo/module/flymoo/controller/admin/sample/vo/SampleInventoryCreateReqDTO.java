package cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 样衣盘点单创建 Request DTO")
@Data
public class SampleInventoryCreateReqDTO {

    @Schema(description = "盘点仓位范围（空=全部仓位）", example = "A-01")
    @Size(max = 64, message = "仓位编码长度不能超过 64")
    private String scopeLocation;

    @Schema(description = "备注")
    @Size(max = 512, message = "备注长度不能超过 512")
    private String remark;

}
