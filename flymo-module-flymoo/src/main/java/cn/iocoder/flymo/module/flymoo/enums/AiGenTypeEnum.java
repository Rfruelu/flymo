package cn.iocoder.flymo.module.flymoo.enums;

import cn.iocoder.flymo.module.ai.enums.model.AiModelTypeEnum;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * AI 生成类型（详设 §4.1）
 *
 * <p>注意与基座 {@link AiModelTypeEnum} 的取值不同：IMAGE 1↔2、VIDEO 2↔4，create 需显式映射校验。</p>
 */
@Getter
@AllArgsConstructor
public enum AiGenTypeEnum {

    IMAGE(1, "图片", AiModelTypeEnum.IMAGE.getType()),
    VIDEO(2, "视频", AiModelTypeEnum.VIDEO.getType());

    private final Integer type;
    private final String name;
    /**
     * 对应的基座 ai_model.type
     */
    private final Integer modelType;

    public static AiGenTypeEnum typeOf(Integer type) {
        for (AiGenTypeEnum value : values()) {
            if (value.getType().equals(type)) {
                return value;
            }
        }
        return null;
    }

}