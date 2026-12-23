package cn.iocoder.flymo.module.flymoo.dal.dataobject.sample;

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
 * 样衣流转留痕 DO（工单 044）
 */
@TableName("flymoo_sample_flow")
@Data
@EqualsAndHashCode(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SampleFlowDO extends TenantBaseDO {

    @TableId
    private Long id;

    private Long sampleId;

    private String sampleCode;

    /**
     * 动作，枚举 {@link cn.iocoder.flymo.module.flymoo.enums.SampleActionEnum}
     */
    private String action;

    private Integer fromStatus;

    private Integer toStatus;

    private Long operatorId;

    private String locationCode;

    private String borrower;

    private LocalDateTime borrowDueTime;

    private String remark;

}
