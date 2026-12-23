package cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - AI 生成计划矩阵 DTO（维度 × 取值 展开为计划项）")
@Data
public class AiGenerationPlanMatrixDTO {

    @Schema(description = "矩阵维度列表")
    private List<Dimension> dimensions;

    @Data
    public static class Dimension {

        @Schema(description = "维度编码，如 color/scene/model/composition/ratio")
        private String dimension;

        @Schema(description = "维度展示名")
        private String label;

        @Schema(description = "维度取值列表")
        private List<Value> values;
    }

    @Data
    public static class Value {

        @Schema(description = "取值（同一维度内唯一）")
        private String value;

        @Schema(description = "取值展示名")
        private String label;

        @Schema(description = "追加到提示词的片段")
        private String prompt;

        @Schema(description = "覆盖基础生成参数（如 ratio）")
        private AiGenParamsDTO params;
    }

}
