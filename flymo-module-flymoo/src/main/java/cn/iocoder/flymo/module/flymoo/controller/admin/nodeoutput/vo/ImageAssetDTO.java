package cn.iocoder.flymo.module.flymoo.controller.admin.nodeoutput.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 图片素材引用 DTO")
@Data
public class ImageAssetDTO {

    @Schema(description = "素材 ID")
    private Long materialId;

    @Schema(description = "文件 URL")
    private String url;

    @Schema(description = "素材名称")
    private String name;

    @Schema(description = "分辨率，如 768x1024（AI 生成取实际像素）")
    private String resolution;

    @Schema(description = "所属生成计划项 ID（非计划任务为空）")
    private Long planItemId;

    @Schema(description = "来源生成任务 ID（031 来源链）")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Long taskId;

    @Schema(description = "来源候选 ID（031 来源链）")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Long candidateId;

    @Schema(description = "候选来源类型：1 原始 / 2 生成 / 3 精修")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Integer sourceType;

    @Schema(description = "原始参考素材 ID 列表")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private List<Long> originalMaterialIds;

    @Schema(description = "生成文件素材 ID")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Long generatedMaterialId;

    @Schema(description = "生成文件 URL")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String generatedUrl;

    @Schema(description = "精修文件素材 ID")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Long refinedMaterialId;

    @Schema(description = "精修文件 URL")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String refinedUrl;

}