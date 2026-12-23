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
 * 素材 DO
 */
@TableName("flymoo_material")
@Data
@EqualsAndHashCode(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MaterialDO extends TenantBaseDO {

    @TableId
    private Long id;

    /**
     * 素材分类 ID
     */
    private Long categoryId;

    /**
     * 素材类型：1 图片 2 视频（冗余分类类型，免 join 过滤）
     */
    private Integer materialType;

    /**
     * 素材名称
     */
    private String name;

    /**
     * 文件 URL（infra 文件服务）
     */
    private String fileUrl;

    /**
     * 分辨率，如 2048x2048
     */
    private String resolution;

    /**
     * 来源：1 上传 2 AI生成 3 道具同步
     */
    private Integer source;

    /**
     * 款号（服装类素材）
     */
    private String styleNo;

    /**
     * 颜色（服装类素材）
     */
    private String color;

}