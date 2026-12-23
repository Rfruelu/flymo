package cn.iocoder.flymo.module.flymoo.dal.dataobject.material;

import cn.iocoder.flymo.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 素材分类 DO（模特/场景/道具/服装等）
 */
@TableName("flymoo_material_category")
@Data
@EqualsAndHashCode(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MaterialCategoryDO extends TenantBaseDO {

    @TableId
    private Long id;

    /**
     * 分类名称
     */
    private String name;

    /**
     * 素材类型：1 图片 2 视频
     */
    private Integer type;

    /**
     * 排序
     */
    private Integer sort;

    /**
     * 状态：0 启用 1 停用（芋道 CommonStatusEnum）
     */
    private Integer status;

}