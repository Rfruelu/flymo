package cn.iocoder.flymo.module.flymoo.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * AI 生成候选结果选用状态（031）
 */
@Getter
@AllArgsConstructor
public enum AiCandidateSelectStatusEnum {

    CANDIDATE(0, "候选"),
    SELECTED(1, "已选用"),
    DISCARDED(2, "已弃用");

    private final Integer status;
    private final String name;

}
