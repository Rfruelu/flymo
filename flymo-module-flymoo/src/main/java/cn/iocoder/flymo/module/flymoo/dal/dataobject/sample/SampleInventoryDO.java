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
 * 样衣盘点单 DO（工单 044）
 */
@TableName("flymoo_sample_inventory")
@Data
@EqualsAndHashCode(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SampleInventoryDO extends TenantBaseDO {

    @TableId
    private Long id;

    private String inventoryNo;

    /**
     * 盘点仓位范围；空 = 全部
     */
    private String scopeLocation;

    /**
     * 状态，枚举 {@link cn.iocoder.flymo.module.flymoo.enums.SampleInventoryStatusEnum}
     */
    private Integer status;

    private Integer itemCount;

    private Integer scannedCount;

    private Integer diffCount;

    private Long operatorId;

    private Long completedBy;

    private LocalDateTime completedTime;

    private String remark;

}
