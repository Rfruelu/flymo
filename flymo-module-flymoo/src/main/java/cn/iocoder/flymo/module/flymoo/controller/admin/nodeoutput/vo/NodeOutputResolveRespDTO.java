package cn.iocoder.flymo.module.flymoo.controller.admin.nodeoutput.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 数据引用解析 Response DTO")
@Data
public class NodeOutputResolveRespDTO {

    @Schema(description = "数据类型")
    private String dataType;

    @Schema(description = "输出内容（ImageAsset[] 等）")
    private Object content;

    @Schema(description = "来源节点编码")
    private String sourceNodeCode;

    @Schema(description = "输出编码")
    private String outputCode;

}