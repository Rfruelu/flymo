package cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo;

import cn.iocoder.flymo.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 样衣盘点单分页 Request DTO")
@Data
@EqualsAndHashCode(callSuper = true)
public class SampleInventoryPageReqDTO extends PageParam {

    @Schema(description = "盘点单号（模糊）")
    private String inventoryNo;

    @Schema(description = "状态：10 进行中 20 已完成")
    private Integer status;

}
