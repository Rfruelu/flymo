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
 * 样衣盘点明细 DO（工单 044）
 */
@TableName("flymoo_sample_inventory_item")
@Data
@EqualsAndHashCode(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SampleInventoryItemDO extends TenantBaseDO {

    @TableId
    private Long id;

    private Long inventoryId;

    private Long sampleId;

    private String sampleCode;

    private Integer expectedStatus;

    private String expectedLocation;

    private Boolean scanned;

    private String actualLocation;

    private Long scanOperatorId;

    private LocalDateTime scanTime;

    /**
     * 差异类型，枚举 {@link cn.iocoder.flymo.module.flymoo.enums.SampleDiffTypeEnum}
     */
    private String diffType;

    private String remark;

}
