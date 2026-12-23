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

import java.util.List;
import java.util.Map;

/**
 * 上新任务操作记录表
 */
@TableName(value = "flymoo_launch_task_record", autoResultMap = true)
@Data
@EqualsAndHashCode(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LaunchTaskRecordDO extends TenantBaseDO {

    @TableId
    private Long id;

    /**
     * Flowable 任务 ID
     */
    private String taskId;

    private Long processId;

    private String nodeCode;

    /**
     * 操作人用户 ID
     */
    private Long operatorId;

    /**
     * 决定（APPROVE / RETURN_*）
     */
    private String decision;

    /**
     * 审核意见
     */
    private String comment;

    /**
     * 附件素材 ID 列表
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<Long> attachments;

    /**
     * formcreate 表单数据快照
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> formData;

}
