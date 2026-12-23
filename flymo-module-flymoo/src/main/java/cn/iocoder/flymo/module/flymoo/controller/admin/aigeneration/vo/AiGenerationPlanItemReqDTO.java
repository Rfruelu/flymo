package cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - AI 生成计划项 Request DTO")
@Data
public class AiGenerationPlanItemReqDTO {

    @Schema(description = "条目展示标签")
    private String label;

    @Schema(description = "款式 ID")
    private Long styleId;

    @Schema(description = "生成类型 1图片 2视频")
    private Integer genType;

    @Schema(description = "模型 ID")
    private Long modelId;

    @Schema(description = "生成参数")
    private AiGenParamsDTO params;

    @Schema(description = "参考素材 ID 列表")
    private List<Long> refMaterialIds;

    @Schema(description = "选用提示词版本 ID")
    private Long promptId;

    @Schema(description = "模板变量值（变量名 -> 值）")
    private Map<String, String> promptVariables;

    @Schema(description = "手填用户提示词")
    private String prompt;

}
