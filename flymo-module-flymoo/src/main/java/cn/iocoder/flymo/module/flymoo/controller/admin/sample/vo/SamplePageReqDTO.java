package cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo;

import cn.iocoder.flymo.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 样衣分页 Request DTO")
@Data
@EqualsAndHashCode(callSuper = true)
public class SamplePageReqDTO extends PageParam {

    @Schema(description = "样衣编码（模糊）")
    private String sampleCode;

    @Schema(description = "款号（模糊）")
    private String styleNo;

    @Schema(description = "颜色")
    private String color;

    @Schema(description = "状态：10 板房 20 拍摄 30 借出 40 归还 50 退板")
    private Integer status;

    @Schema(description = "仓位编码")
    private String locationCode;

    @Schema(description = "借用人（模糊）")
    private String borrower;

    @Schema(description = "仅看超期未还")
    private Boolean onlyOverdue;

}
