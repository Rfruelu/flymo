package cn.iocoder.flymo.module.flymoo.controller.admin.task.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 组件输出项 DTO")
@Data
public class NodeOutputItemDTO {

    @Schema(description = "款式 ID；0=流程级")
    private Long styleId = 0L;

    @Schema(description = "输出编码")
    private String outputCode;

    @Schema(description = "数据类型")
    private String dataType;

    @Schema(description = "输出内容 JSON")
    private Object content;

}