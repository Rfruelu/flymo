package cn.iocoder.flymo.module.flymoo.controller.admin.ledger.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 台账关联 AI 任务 DTO")
@Data
public class LedgerAiTaskDTO {

    @Schema(description = "AI 生成任务 ID")
    private Long id;

    @Schema(description = "触发节点编码")
    private String nodeCode;

    @Schema(description = "款式 ID；0 = 流程级")
    private Long styleId;

    @Schema(description = "生成类型：1 图片 2 视频")
    private Integer genType;

    @Schema(description = "生成类型名称")
    private String genTypeName;

    @Schema(description = "任务状态")
    private Integer status;

    @Schema(description = "任务状态名称")
    private String statusName;

    @Schema(description = "失败原因（入库前已脱敏）")
    private String errorMsg;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;

}
