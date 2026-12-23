package cn.iocoder.flymo.module.flymoo.dal.dataobject.style;

import cn.iocoder.flymo.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 上新款式表（静物拍摄节点确认）
 */
@TableName("flymoo_launch_style")
@Data
@EqualsAndHashCode(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LaunchStyleDO extends TenantBaseDO {

    @TableId
    private Long id;

    /**
     * 上新流程业务主表 ID
     */
    private Long processId;

    private String styleNo;

    private String styleName;

    private String color;

    /**
     * 排序（第几款）
     */
    private Integer sort;

}
