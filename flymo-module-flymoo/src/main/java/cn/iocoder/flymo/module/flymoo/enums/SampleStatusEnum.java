package cn.iocoder.flymo.module.flymoo.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 样衣状态（工单 044）
 */
@Getter
@AllArgsConstructor
public enum SampleStatusEnum {

    IN_BOARD(10, "板房"),
    SHOOTING(20, "拍摄"),
    BORROWED(30, "借出"),
    RETURNED(40, "归还"),
    RETURN_BOARD(50, "退板");

    private final Integer status;
    private final String name;

    public static SampleStatusEnum of(Integer status) {
        if (status == null) {
            return null;
        }
        for (SampleStatusEnum value : values()) {
            if (value.status.equals(status)) {
                return value;
            }
        }
        return null;
    }

    public static String nameOf(Integer status) {
        SampleStatusEnum value = of(status);
        return value != null ? value.name : "";
    }

}
