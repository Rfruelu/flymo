package cn.iocoder.flymo.module.flymoo.controller.admin.nodeoutput.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 数据引用解析 Request DTO")
@Data
public class NodeOutputResolveReqDTO {

    @Schema(description = "当前流程业务主表 id", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "processId 不能为空")
    private Long processId;

    @Schema(description = "来源节点编码", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "来源节点不能为空")
    private String sourceNodeCode;

    @Schema(description = "组件输出编码", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "输出编码不能为空")
    private String outputCode;

    @Schema(description = "款式范围 ALL/指定")
    private String styleScope = "ALL";

    @Schema(description = "指定款式 ID")
    private Long styleId;

    @Schema(description = "引用方声明的数据类型，非空时与输出 dataType 比对")
    private String expectedDataType;

}