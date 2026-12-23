package cn.iocoder.flymo.module.flymoo.dal.dataobject.task;

import cn.iocoder.flymo.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 上新节点输出表（formcreate 组件输出自动汇总，随表单保存覆盖）
 */
@TableName(value = "flymoo_launch_node_output", autoResultMap = true)
@Data
@EqualsAndHashCode(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LaunchNodeOutputDO extends TenantBaseDO {

    @TableId
    private Long id;

    private Long processId;

    /**
     * 来源节点编码
     */
    private String nodeCode;

    /**
     * 款式 ID；0 = 流程级（全部款式）
     */
    private Long styleId;

    /**
     * 组件输出编码，如 images
     */
    private String outputCode;

    /**
     * 数据类型，如 ImageAsset[]
     */
    private String dataType;

    /**
     * 输出内容 JSON（ImageAsset[] 等）
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private Object content;

    /**
     * 来源任务 ID（追溯）
     */
    private String taskId;

}