package cn.iocoder.flymo.module.flymoo.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 上新分支类型：平台审核结果按分支隔离落库（详设 §3.6 / §5.5）
 */
@Getter
@AllArgsConstructor
public enum BranchTypeEnum {

    MAIN("MAIN"),
    MANUAL_PAGE_BRANCH("MANUAL_PAGE_BRANCH");

    private final String type;

}