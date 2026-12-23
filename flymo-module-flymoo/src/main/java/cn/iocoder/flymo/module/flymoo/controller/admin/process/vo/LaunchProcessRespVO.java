package cn.iocoder.flymo.module.flymoo.controller.admin.process.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 上新流程 Response VO")
@Data
public class LaunchProcessRespVO {

    @Schema(description = "业务主表 id")
    private Long id;

    @Schema(description = "Flowable 流程实例 ID")
    private String processInstanceId;

    @Schema(description = "业务单号")
    private String businessKey;

    @Schema(description = "开发年份")
    private String developYear;

    @Schema(description = "季节")
    private String season;

    @Schema(description = "主推平台")
    private String mainPlatform;

    @Schema(description = "是否重点款")
    private Boolean keyStyle;

    @Schema(description = "业务状态：10 RUNNING 20 COMPLETED 30 TERMINATED")
    private Integer status;

    @Schema(description = "样衣交付计划开始时间")
    private LocalDateTime sampleDeliveryStartTime;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}