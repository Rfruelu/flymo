package cn.iocoder.flymo.module.flymoo.controller.admin.ledger.vo;

import cn.iocoder.flymo.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 款号全链路进度台账分页 Request DTO")
@Data
@EqualsAndHashCode(callSuper = true)
public class LaunchLedgerPageReqDTO extends PageParam {

    @Schema(description = "业务单号")
    private String businessKey;

    @Schema(description = "款号（模糊）")
    private String styleNo;

    @Schema(description = "颜色（模糊）")
    private String color;

    @Schema(description = "开发年份")
    private String developYear;

    @Schema(description = "季节")
    private String season;

    @Schema(description = "主推平台")
    private String mainPlatform;

    @Schema(description = "流程状态：10 RUNNING 20 COMPLETED 30 TERMINATED")
    private Integer status;

    @Schema(description = "当前节点编码")
    private String nodeCode;

    @Schema(description = "仅看逾期")
    private Boolean onlyOverdue;

    @Schema(description = "仅看款号+颜色冲突")
    private Boolean conflictOnly;

}
