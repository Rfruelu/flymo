package cn.iocoder.flymo.module.flymoo.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * AI 生成候选结果来源类型（031）
 */
@Getter
@AllArgsConstructor
public enum AiCandidateSourceEnum {

    ORIGINAL(1, "原始"),
    GENERATED(2, "生成"),
    REFINED(3, "精修");

    private final Integer sourceType;
    private final String name;

}
