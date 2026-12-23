package cn.iocoder.flymo.module.flymoo.dal.dataobject.process;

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
 * 上新流程业务主表
 */
@TableName("flymoo_launch_process")
@Data
@EqualsAndHashCode(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LaunchProcessDO extends TenantBaseDO {

    @TableId
    private Long id;

    /**
     * Flowable 流程实例 ID
     */
    private String processInstanceId;

    /**
     * 业务单号（唯一）
     */
    private String businessKey;

    private String developYear;

    private String season;

    private String mainPlatform;

    /**
     * 是否重点款
     */
    private Boolean keyStyle;

    /**
     * 状态，见 {@link cn.iocoder.flymo.module.flymoo.enums.LaunchProcessStatusEnum}
     */
    private Integer status;

    /**
     * 样衣交付计划开始时间
     */
    private LocalDateTime sampleDeliveryStartTime;

    private String terminationReason;

    private String terminatedBy;

    private LocalDateTime terminatedAt;

}
