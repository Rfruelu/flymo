package cn.iocoder.flymo.module.flymoo.controller.admin.style.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 款式确认 Request DTO")
@Data
public class StyleConfirmReqDTO {

    @Schema(description = "业务主表 id", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "processId 不能为空")
    private Long processId;

    @Schema(description = "静物拍摄任务 ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "task-1")
    @NotBlank(message = "taskId 不能为空")
    @Size(max = 64, message = "taskId 长度不能超过 64")
    private String taskId;

    @Schema(description = "款式列表", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "款式列表不能为空")
    @Valid
    private List<@NotNull(message = "款式不能为空") StyleItemDTO> styles;

    @Schema(description = "管理后台 - 款式确认明细 Request DTO")
    @Data
    public static class StyleItemDTO {

        @Schema(description = "款号", requiredMode = Schema.RequiredMode.REQUIRED, example = "S001")
        @NotBlank(message = "款号不能为空")
        @Size(max = 64, message = "款号长度不能超过 64")
        private String styleNo;

        @Schema(description = "款式名", example = "连衣裙")
        @Size(max = 128, message = "款式名长度不能超过 128")
        private String styleName;

        @Schema(description = "颜色", example = "红色")
        @Size(max = 64, message = "颜色长度不能超过 64")
        private String color;

        @Schema(description = "排序", example = "1")
        private Integer sort;
    }
}
