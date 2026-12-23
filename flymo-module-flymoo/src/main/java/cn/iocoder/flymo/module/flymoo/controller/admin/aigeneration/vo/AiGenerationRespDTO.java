package cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - AI 生成任务 Response DTO")
@Data
public class AiGenerationRespDTO {

    @Schema(description = "任务 ID")
    private Long id;

    @Schema(description = "业务主表 id")
    private Long processId;

    @Schema(description = "节点编码")
    private String nodeCode;

    @Schema(description = "款式 ID")
    private Long styleId;

    @Schema(description = "生成类型")
    private Integer genType;

    @Schema(description = "模型 ID")
    private Long modelId;

    @Schema(description = "生成参数")
    private AiGenParamsDTO params;

    @Schema(description = "选用提示词版本 ID；0=手填")
    private Long promptId;

    @Schema(description = "提示词模板编码快照")
    private String promptTemplateCode;

    @Schema(description = "提示词模板版本快照；0=手填")
    private Integer promptVersion;

    @Schema(description = "提示词变量值快照")
    private Map<String, String> promptVariables;

    @Schema(description = "提示词负面词快照")
    private String promptNegativePrompt;

    @Schema(description = "提示词快照（渲染后文本）")
    private String promptSnapshot;

    @Schema(description = "状态")
    private Integer status;

    @Schema(description = "结果素材 ID 列表")
    private List<Long> resultMaterialIds;

    @Schema(description = "失败原因")
    private String errorMsg;

    @Schema(description = "规范请求指纹")
    private String requestFingerprint;

    @Schema(description = "所属生成计划 ID")
    private Long planId;

    @Schema(description = "所属生成计划项 ID")
    private Long planItemId;

    @Schema(description = "结果未知人工重试确认原因")
    private String retryConfirmReason;

    @Schema(description = "结果未知人工重试确认时间")
    private LocalDateTime retryConfirmedAt;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}