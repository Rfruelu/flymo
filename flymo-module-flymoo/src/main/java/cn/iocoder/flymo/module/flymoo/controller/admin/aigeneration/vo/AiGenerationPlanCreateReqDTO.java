package cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - AI 生成计划预览 Request DTO")
@Data
public class AiGenerationPlanCreateReqDTO {

    @Schema(description = "计划幂等请求 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "requestId 不能为空")
    private String requestId;

    @Schema(description = "业务主表 id", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "processId 不能为空")
    private Long processId;

    @Schema(description = "触发节点编码", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "nodeCode 不能为空")
    private String nodeCode;

    @Schema(description = "款式 ID")
    private Long styleId = 0L;

    @Schema(description = "生成类型 1图片 2视频", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "genType 不能为空")
    private Integer genType;

    @Schema(description = "模型 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "modelId 不能为空")
    private Long modelId;

    @Schema(description = "生成参数", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "生成参数不能为空")
    @Valid
    private AiGenParamsDTO params;

    @Schema(description = "参考素材 ID 列表")
    private List<Long> refMaterialIds;

    @Schema(description = "选用提示词版本 ID")
    private Long promptId;

    @Schema(description = "模板变量值（变量名 -> 值）")
    private Map<String, String> promptVariables;

    @Schema(description = "手填用户提示词")
    private String prompt;

    @Schema(description = "多条目计划；为空则按顶层参数生成单条目")
    @Valid
    private List<AiGenerationPlanItemReqDTO> items;

    @Schema(description = "批量矩阵（维度 × 取值笛卡尔积展开计划项）")
    @Valid
    private AiGenerationPlanMatrixDTO matrix;

}
