package cn.iocoder.flymo.module.flymoo.controller.admin.process.vo;

import cn.iocoder.flymo.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 上新流程分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class LaunchProcessPageReqVO extends PageParam {

    @Schema(description = "业务单号")
    private String businessKey;

    @Schema(description = "开发年份")
    private String developYear;

    @Schema(description = "业务状态：10 RUNNING 20 COMPLETED 30 TERMINATED")
    private Integer status;

}