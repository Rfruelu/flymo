package cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo;

import cn.iocoder.flymo.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 提示词分页 Request DTO")
@Data
@EqualsAndHashCode(callSuper = true)
public class PromptPageReqDTO extends PageParam {

    @Schema(description = "类别 ID")
    private Long categoryId;

    @Schema(description = "模板编码")
    private String templateCode;

    @Schema(description = "名称（模糊）")
    private String name;

    @Schema(description = "状态 0启用 1停用；选择器传 0 只取启用项")
    private Integer status;

}