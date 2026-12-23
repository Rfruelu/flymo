package cn.iocoder.flymo.module.flymoo.controller.admin.ledger.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 台账最近驳回信息 DTO")
@Data
public class LedgerRejectInfoDTO {

    @Schema(description = "驳回节点编码")
    private String nodeCode;

    @Schema(description = "决定值")
    private String decision;

    @Schema(description = "驳回意见")
    private String comment;

    @Schema(description = "操作人用户 ID")
    private Long operatorId;

    @Schema(description = "记录时间")
    private LocalDateTime createTime;

}
