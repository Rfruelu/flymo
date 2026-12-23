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
 * 样衣档案 DO（工单 044）
 */
@TableName("flymoo_sample")
@Data
@EqualsAndHashCode(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SampleDO extends TenantBaseDO {

    @TableId
    private Long id;

    /**
     * 样衣编码（唯一）
     */
    private String sampleCode;

    /**
     * 关联款式 ID（flymoo_launch_style.id）
     */
    private Long styleId;

    /**
     * 冗余：款式所属流程 ID
     */
    private Long processId;

    /**
     * 冗余：款号（取自款式）
     */
    private String styleNo;

    /**
     * 冗余：款式名（取自款式）
     */
    private String styleName;

    /**
     * 冗余：颜色（取自款式）
     */
    private String color;

    /**
     * 状态，枚举 {@link cn.iocoder.flymo.module.flymoo.enums.SampleStatusEnum}
     */
    private Integer status;

    /**
     * 仓位编码
     */
    private String locationCode;

    /**
     * 借用人
     */
    private String borrower;

    /**
     * 预计归还时间
     */
    private LocalDateTime borrowDueTime;

    /**
     * 借出时间
     */
    private LocalDateTime borrowedAt;

    /**
     * 入库时间（退板日期规则基准）
     */
    private LocalDateTime inStockTime;

    /**
     * 备注
     */
    private String remark;

}
