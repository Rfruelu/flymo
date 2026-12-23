package cn.iocoder.flymo.module.flymoo.controller.admin.task.vo;

import cn.iocoder.flymo.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 上新任务分页 Request DTO")
@Data
@EqualsAndHashCode(callSuper = true)
public class LaunchTaskPageReqDTO extends PageParam {

    @Schema(description = "节点菜单编码", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "nodeCode 不能为空")
    private String nodeCode;

    @Schema(description = "开发年份")
    private String developYear;

    @Schema(description = "主推平台")
    private String mainPlatform;

    @Schema(description = "创建人")
    private String creator;

    @Schema(description = "仅我的待办")
    private Boolean onlyMine = true;

}