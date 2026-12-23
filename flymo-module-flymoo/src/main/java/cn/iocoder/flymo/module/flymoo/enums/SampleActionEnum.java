package cn.iocoder.flymo.module.flymoo.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 样衣流转动作（工单 044）
 */
@Getter
@AllArgsConstructor
public enum SampleActionEnum {

    CREATE("CREATE", "创建"),
    BORROW("BORROW", "借出"),
    SHOOT("SHOOT", "拍摄"),
    RETURN("RETURN", "归还"),
    SHELVE("SHELVE", "归位"),
    RETURN_BOARD("RETURN_BOARD", "退板"),
    INVENTORY("INVENTORY", "盘点");

    private final String action;
    private final String name;

    public static SampleActionEnum of(String action) {
        if (action == null) {
            return null;
        }
        for (SampleActionEnum value : values()) {
            if (value.action.equals(action)) {
                return value;
            }
        }
        return null;
    }

}
