package cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 样衣流转留痕 Response DTO")
@Data
public class SampleFlowRespDTO {

    @Schema(description = "主键")
    private Long id;

    @Schema(description = "样衣 ID")
    private Long sampleId;

    @Schema(description = "样衣编码")
    private String sampleCode;

    @Schema(description = "动作")
    private String action;

    @Schema(description = "动作名称")
    private String actionName;

    @Schema(description = "流转前状态")
    private Integer fromStatus;

    @Schema(description = "流转前状态名称")
    private String fromStatusName;

    @Schema(description = "流转后状态")
    private Integer toStatus;

    @Schema(description = "流转后状态名称")
    private String toStatusName;

    @Schema(description = "操作人用户 ID")
    private Long operatorId;

    @Schema(description = "仓位编码")
    private String locationCode;

    @Schema(description = "借用人")
    private String borrower;

    @Schema(description = "预计归还时间")
    private LocalDateTime borrowDueTime;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "操作时间")
    private LocalDateTime createTime;

}
