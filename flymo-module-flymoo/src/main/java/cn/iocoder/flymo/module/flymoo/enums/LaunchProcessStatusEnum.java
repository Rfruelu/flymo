package cn.iocoder.flymo.module.flymoo.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 上新流程业务状态
 */
@Getter
@AllArgsConstructor
public enum LaunchProcessStatusEnum {

    RUNNING(10, "进行中"),
    COMPLETED(20, "已完成"),
    TERMINATED(30, "已终止");

    private final Integer status;
    private final String name;

}
