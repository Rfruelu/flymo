package cn.iocoder.flymo.module.flymoo.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 盘点明细差异类型（工单 044）
 */
@Getter
@AllArgsConstructor
public enum SampleDiffTypeEnum {

    NORMAL("NORMAL", "正常"),
    LOCATION_DIFF("LOCATION_DIFF", "位置差异"),
    MISSING("MISSING", "盘亏");

    private final String type;
    private final String name;

}
