package cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - AI 生成精修候选上传 Request DTO")
@Data
public class AiGenerationRefineReqDTO {

    @Schema(description = "生成任务编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "500")
    @NotNull(message = "生成任务编号不能为空")
    private Long taskId;

    @Schema(description = "精修素材编号（已上传至素材库）", requiredMode = Schema.RequiredMode.REQUIRED, example = "800")
    @NotNull(message = "精修素材编号不能为空")
    private Long materialId;

}
