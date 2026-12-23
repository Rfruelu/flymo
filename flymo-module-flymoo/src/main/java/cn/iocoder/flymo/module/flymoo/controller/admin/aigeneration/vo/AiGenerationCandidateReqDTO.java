package cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - AI 生成候选结果选用/弃用 Request DTO")
@Data
public class AiGenerationCandidateReqDTO {

    @Schema(description = "生成任务编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "500")
    @NotNull(message = "生成任务编号不能为空")
    private Long taskId;

    @Schema(description = "候选结果编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "900")
    @NotNull(message = "候选结果编号不能为空")
    private Long candidateId;

}
