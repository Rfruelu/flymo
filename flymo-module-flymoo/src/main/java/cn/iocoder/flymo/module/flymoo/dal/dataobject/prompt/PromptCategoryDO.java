package cn.iocoder.flymo.module.flymoo.dal.dataobject.prompt;

import cn.iocoder.flymo.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 提示词类别 DO
 */
@TableName("flymoo_prompt_category")
@Data
@EqualsAndHashCode(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PromptCategoryDO extends TenantBaseDO {

    @TableId
    private Long id;

    /**
     * 类别名称
     */
    private String name;

    /**
     * 描述
     */
    private String description;

}