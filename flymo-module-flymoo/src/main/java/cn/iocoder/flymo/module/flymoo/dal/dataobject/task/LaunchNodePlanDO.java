package cn.iocoder.flymo.module.flymoo.dal.dataobject.task;

import cn.iocoder.flymo.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 上新节点计划表（企划最小集）
 *
 * 逾期 = plan_end_time < now 且任务未完成，列表查询时计算，不落冗余字段
 */
@TableName("flymoo_launch_node_plan")
@Data
@EqualsAndHashCode(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LaunchNodePlanDO extends TenantBaseDO {

    @TableId
    private Long id;

    private Long processId;

    /**
     * 节点编码（= BPMN formKey）
     */
    private String nodeCode;

    private LocalDateTime planStartTime;

    private LocalDateTime planEndTime;

    /**
     * 计划耗时（分钟）
     */
    private Integer planDuration;

}