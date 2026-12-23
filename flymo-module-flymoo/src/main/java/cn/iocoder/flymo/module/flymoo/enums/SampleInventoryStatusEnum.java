package cn.iocoder.flymo.module.flymoo.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 样衣盘点单状态（工单 044）
 */
@Getter
@AllArgsConstructor
public enum SampleInventoryStatusEnum {

    OPEN(10, "进行中"),
    COMPLETED(20, "已完成");

    private final Integer status;
    private final String name;

    public static String nameOf(Integer status) {
        for (SampleInventoryStatusEnum value : values()) {
            if (value.status.equals(status)) {
                return value.name;
            }
        }
        return "";
    }

}
