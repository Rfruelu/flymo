package cn.iocoder.flymo.module.flymoo.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 素材类型（详设 §4.1）；flymoo_material.material_type 冗余自所属分类的 type
 */
@Getter
@AllArgsConstructor
public enum MaterialTypeEnum {

    IMAGE(1, "图片"),
    VIDEO(2, "视频");

    private final Integer type;
    private final String name;

}