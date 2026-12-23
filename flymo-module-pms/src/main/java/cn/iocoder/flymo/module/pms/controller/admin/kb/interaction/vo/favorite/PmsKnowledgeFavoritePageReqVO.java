package cn.iocoder.flymo.module.pms.controller.admin.kb.interaction.vo.favorite;

import cn.iocoder.flymo.framework.common.pojo.PageParam;
import cn.iocoder.flymo.framework.common.validation.InEnum;
import cn.iocoder.flymo.module.pms.enums.kb.PmsKnowledgeObjectTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - PMS 知识收藏（关注）分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class PmsKnowledgeFavoritePageReqVO extends PageParam {

    @Schema(description = "对象类型", example = "3")
    @InEnum(value = PmsKnowledgeObjectTypeEnum.class, message = "对象类型必须是 {value}")
    private Integer type;

}
