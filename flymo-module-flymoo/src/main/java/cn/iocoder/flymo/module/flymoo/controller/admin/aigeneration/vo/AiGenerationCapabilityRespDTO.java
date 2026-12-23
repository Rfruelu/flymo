package cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * AI 模型能力 Response DTO（详设 §2.6.2 / §5.8.2）：前端据此渲染档位，不硬编码。
 */
@Schema(description = "管理后台 - AI 模型能力 Response DTO")
@Data
public class AiGenerationCapabilityRespDTO {

    @Schema(description = "尺寸档位（含生成尺寸与超分倍数）")
    private List<SizeTier> sizeTiers;

    @Schema(description = "模型能力 ID（如 WANX_21_T2I / WANX_21_IMAGE_EDIT）")
    private String capabilityId;

    @Schema(description = "模型能力类型（IMAGE_T2I / IMAGE_EDIT / VIDEO_*）")
    private String capabilityKind;

    @Schema(description = "可用比例")
    private List<String> ratios;

    @Schema(description = "单次最大数量")
    private Integer maxCount;

    @Schema(description = "超分是否可用")
    private Boolean upscaleEnabled;

    @Schema(description = "最大超分倍数")
    private Integer maxFactor;

    @Schema(description = "图像编辑功能枚举（仅 IMAGE_EDIT）")
    private List<String> functions;

    @Schema(description = "参考素材角色（视频/编辑）")
    private List<RefRole> refRoles;

    @Schema(description = "是否支持下发负面词")
    private Boolean negativePromptEnabled;

    @Schema(description = "是否支持下发随机种子")
    private Boolean seedEnabled;

    @Schema(description = "参考素材角色定义")
    @Data
    public static class RefRole {

        @Schema(description = "角色")
        private String role;

        @Schema(description = "最大数量")
        private Integer maxCount;

        @Schema(description = "上游字段路径")
        private String providerField;
    }

    @Schema(description = "尺寸档位")
    @Data
    public static class SizeTier {

        @Schema(description = "档位 1K/2K/4K")
        private String tier;

        @Schema(description = "目标长边")
        private Integer longEdge;

        @Schema(description = "实际生成长边 = min(longEdge, maxSide)")
        private Integer genLongEdge;

        @Schema(description = "超分倍数（1 = 无需超分）")
        private Integer upscaleFactor;

        @Schema(description = "是否可选：需超分但超分不可用时为 false")
        private Boolean available;
    }

}