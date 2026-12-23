package cn.iocoder.flymo.module.flymoo.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * AI 生成任务状态（详设 §4.1）
 *
 * <p>终态 SUCCEEDED/FAILED/CANCELED 不可逆，唯一例外是 retry 的 FAILED→PENDING。</p>
 */
@Getter
@AllArgsConstructor
public enum AiGenerationStatusEnum {

    PENDING(10, "待提交"),
    RUNNING(20, "生成中"),
    SUCCEEDED(30, "已成功"),
    FAILED(40, "已失败"),
    CANCELED(50, "已取消"),
    OUTCOME_UNKNOWN(60, "结果未知");

    private final Integer status;
    private final String name;

}