package cn.iocoder.flymo.module.flymoo.service.aigeneration.capability;

import java.util.List;
import java.util.Map;

/**
 * 模型能力元数据（工单 030）：字段 / 取值 / 必填性 / 互斥关系 / 参考图角色 / 时长比例限制的唯一来源。
 *
 * <p>官方文档来源与核实日期随能力固化（{@link #docUrl()} / {@link #verifiedDate()}）；
 * 请求字段未在本元数据中声明时，前置校验直接拒绝。新增模型或参数必须先补元数据并核实官方文档。</p>
 */
public record ModelCapability(
        String id,
        String displayName,
        String provider,
        Kind kind,
        List<String> modelCodePrefixes,
        Map<String, ParamSpec> requestParams,
        Map<String, ParamSpec> providerParams,
        List<RefRoleSpec> refRoles,
        List<List<String>> allowedRefCombos,
        List<String> requireAnyOfRoles,
        List<String> mutexRules,
        boolean promptRequired,
        Integer promptMaxLength,
        String docUrl,
        String verifiedDate
) {

    public enum Kind {
        IMAGE_T2I,
        IMAGE_EDIT,
        VIDEO_T2V,
        VIDEO_I2V,
        VIDEO_REFERENCE
    }

    public boolean matchesModelCode(String modelCode) {
        if (modelCode == null) {
            return false;
        }
        return modelCodePrefixes.stream().anyMatch(modelCode::startsWith);
    }

    public ParamSpec requestParam(String name) {
        return requestParams.get(name);
    }

    /**
     * 请求参数元数据：name 为 flymoo 请求字段名，providerField 为上游字段路径（见 providerParams）。
     *
     * @param allowedValues       枚举取值；数字参数也可用 allowedValues 声明范围外的特例（如 Seedance duration=-1）
     * @param minValue            数值下界（含）
     * @param maxValue            数值上界（含）
     * @param maxLength           字符串最大长度
     * @param defaultValue        默认值说明
     * @param forwarded           是否由当前适配器真实下发上游
     * @param requiredWhenParam   条件必填：当（同请求的）某字段取值命中 requiredWhenValues 时必须提供
     * @param activeWhenParam     仅当某字段取值命中 activeWhenValues 时允许提供（互斥约束）
     * @param activeWhenValues    允许激活的取值集合
     */
    public record ParamSpec(
            String name,
            String type,
            boolean required,
            List<String> allowedValues,
            Double minValue,
            Double maxValue,
            Integer maxLength,
            String defaultValue,
            boolean forwarded,
            String requiredWhenParam,
            List<String> requiredWhenValues,
            String activeWhenParam,
            List<String> activeWhenValues,
            String description
    ) {
    }

    public record RefRoleSpec(
            String role,
            String providerField,
            int maxCount,
            String constraints,
            boolean forwarded
    ) {
    }

}
