package cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - AI 生成候选结果 Response DTO（031 含来源链）")
@Data
public class AiGenerationCandidateRespDTO {

    @Schema(description = "候选结果编号")
    private Long id;

    @Schema(description = "生成任务编号")
    private Long taskId;

    @Schema(description = "上新流程业务主表 ID")
    private Long processId;

    @Schema(description = "触发节点编码")
    private String nodeCode;

    @Schema(description = "款式 ID；0=流程级")
    private Long styleId;

    @Schema(description = "生成类型：1 图片 / 2 视频")
    private Integer genType;

    @Schema(description = "所属生成计划 ID")
    private Long planId;

    @Schema(description = "所属生成计划项 ID")
    private Long planItemId;

    @Schema(description = "来源类型：1 原始 / 2 生成 / 3 精修")
    private Integer sourceType;

    @Schema(description = "候选素材 ID")
    private Long materialId;

    @Schema(description = "候选文件 URL")
    private String fileUrl;

    @Schema(description = "候选名称")
    private String name;

    @Schema(description = "分辨率")
    private String resolution;

    @Schema(description = "精修来源候选 ID")
    private Long parentCandidateId;

    @Schema(description = "选用状态：0 候选 / 1 已选用 / 2 已弃用")
    private Integer selectStatus;

    @Schema(description = "选用操作人")
    private Long selectedBy;

    @Schema(description = "选用时间")
    private LocalDateTime selectedAt;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "原始参考素材 ID 列表")
    private List<Long> originalMaterialIds;

    @Schema(description = "生成文件素材 ID")
    private Long generatedMaterialId;

    @Schema(description = "生成文件 URL")
    private String generatedUrl;

    @Schema(description = "精修文件素材 ID")
    private Long refinedMaterialId;

    @Schema(description = "精修文件 URL")
    private String refinedUrl;

}
