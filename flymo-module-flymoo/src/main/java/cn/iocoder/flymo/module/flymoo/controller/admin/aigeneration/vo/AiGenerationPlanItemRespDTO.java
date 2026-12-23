package cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - AI 生成计划项 Response DTO")
@Data
public class AiGenerationPlanItemRespDTO {

    private Long id;

    private Long planId;

    private Integer itemIndex;

    private String label;

    private Long styleId;

    private Integer genType;

    private Long modelId;

    private AiGenParamsDTO params;

    private List<Long> refMaterialIds;

    private Long promptId;

    private String promptTemplateCode;

    private Integer promptVersion;

    private Map<String, String> promptVariables;

    private String promptNegativePrompt;

    private String prompt;

    private String promptSnapshot;

    private String requestFingerprint;

    private Map<String, String> matrixValues;

    private Long taskId;

    private Integer taskStatus;

    private String taskErrorMsg;

}
