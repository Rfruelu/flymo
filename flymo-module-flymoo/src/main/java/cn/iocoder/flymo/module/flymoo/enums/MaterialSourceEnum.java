package cn.iocoder.flymo.module.flymoo.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 素材来源（详设 §4.1）
 */
@Getter
@AllArgsConstructor
public enum MaterialSourceEnum {

    UPLOAD(1, "上传"),
    AI_GENERATED(2, "AI生成"),
    PROP_SYNC(3, "道具同步");

    private final Integer source;
    private final String name;

}