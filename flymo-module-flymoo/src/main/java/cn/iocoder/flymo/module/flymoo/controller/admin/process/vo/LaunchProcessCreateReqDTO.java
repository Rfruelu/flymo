package cn.iocoder.flymo.module.flymoo.controller.admin.process.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 启动上新流程 Request DTO")
@Data
public class LaunchProcessCreateReqDTO {

    @Schema(description = "业务单号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "业务单号不能为空")
    private String businessKey;

    @Schema(description = "开发年份", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "开发年份不能为空")
    private String developYear;

    @Schema(description = "季节", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "季节不能为空")
    private String season;

    @Schema(description = "主推平台", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "主推平台不能为空")
    private String mainPlatform;

    @Schema(description = "是否重点款", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "是否重点款不能为空")
    private Boolean keyStyle;

    @Schema(description = "样衣交付计划开始时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "样衣交付计划开始时间不能为空")
    private LocalDateTime sampleDeliveryStartTime;

    @Schema(description = "各节点办理人", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "节点办理人不能为空")
    private Map<String, String> assignees;

    @Schema(description = "搭配方案顺序会签人", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "搭配方案审核人不能为空")
    private List<Long> stylingPlanReviewerIds;

    @Schema(description = "页面审核人", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "页面审核人不能为空")
    private List<Long> pageReviewerIds;

    @Schema(description = "上新平台列表", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "上新平台不能为空")
    @Valid
    private List<LaunchTargetDTO> launchTargets;

    @Schema(description = "是否需要静物图补色", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "是否需要补色不能为空")
    private Boolean needStillImageColorCorrection;

    @Schema(description = "是否需要视频脚本", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "是否需要视频脚本不能为空")
    private Boolean needVideoScriptProduction;

}