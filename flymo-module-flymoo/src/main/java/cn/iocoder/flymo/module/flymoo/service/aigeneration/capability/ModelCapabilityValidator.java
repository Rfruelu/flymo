package cn.iocoder.flymo.module.flymoo.service.aigeneration.capability;

import cn.hutool.core.util.StrUtil;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.flymo.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_PARAM_UNDECLARED;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_PARAM_UNSUPPORTED;

/**
 * 模型能力前置校验（工单 030）：按能力矩阵拒绝未声明字段、越界/非法取值、条件必填与互斥、
 * 提示词超长与非法参考图角色组合。所有失败均在落库与付费调用前抛出。
 */
@Component
public class ModelCapabilityValidator {

    /**
     * @param capability     模型能力元数据
     * @param requestValues  请求中携带的参数（含 JSON 未声明字段）
     * @param promptSnapshot 提示词快照（promptId 拼接后 / 手填）
     * @param refRoles       参考图角色（来自 refMaterialIds 的位置角色；空/未使用传空集合）
     */
    public void validate(ModelCapability capability, Map<String, Object> requestValues,
                         String promptSnapshot, List<String> refRoles) {
        if (capability == null) {
            throw exception(AI_PARAM_UNSUPPORTED);
        }
        Map<String, Object> values = requestValues == null ? Collections.emptyMap() : requestValues;
        validateUndeclaredFields(capability, values);
        validateDeclaredParams(capability, values);
        validatePrompt(capability, promptSnapshot);
        validateRefRoles(capability, refRoles);
    }

    private void validateUndeclaredFields(ModelCapability capability, Map<String, Object> values) {
        List<String> undeclared = new ArrayList<>();
        for (String name : values.keySet()) {
            if (!capability.requestParams().containsKey(name)) {
                undeclared.add(name);
            }
        }
        if (!undeclared.isEmpty()) {
            Collections.sort(undeclared);
            throw exception(AI_PARAM_UNDECLARED, String.join(", ", undeclared));
        }
    }

    private void validateDeclaredParams(ModelCapability capability, Map<String, Object> values) {
        for (ModelCapability.ParamSpec spec : capability.requestParams().values()) {
            Object value = values.get(spec.name());
            if (value == null) {
                if (spec.required()) {
                    throw exception(AI_PARAM_UNSUPPORTED);
                }
                if (spec.requiredWhenParam() != null && isConditionMet(values, spec.requiredWhenParam(),
                        spec.requiredWhenValues())) {
                    throw exception(AI_PARAM_UNSUPPORTED);
                }
                continue;
            }
            // 条件互斥：仅当控制字段命中允许值时才允许携带该参数
            if (spec.activeWhenParam() != null && !isConditionMet(values, spec.activeWhenParam(),
                    spec.activeWhenValues())) {
                throw exception(AI_PARAM_UNSUPPORTED);
            }
            validateValue(spec, value);
        }
    }

    private boolean isConditionMet(Map<String, Object> values, String controlParam, List<String> expectedValues) {
        if (expectedValues == null || expectedValues.isEmpty()) {
            return false;
        }
        Object control = values.get(controlParam);
        if (control == null) {
            return false;
        }
        return expectedValues.contains(String.valueOf(control));
    }

    private void validateValue(ModelCapability.ParamSpec spec, Object value) {
        String type = spec.type();
        String normalized;
        Double numeric = null;
        switch (type) {
            case "string" -> {
                if (!(value instanceof String str)) {
                    throw exception(AI_PARAM_UNSUPPORTED);
                }
                if (spec.maxLength() != null && str.length() > spec.maxLength()) {
                    throw exception(AI_PARAM_UNSUPPORTED);
                }
                normalized = str;
            }
            case "int", "double" -> {
                if (!(value instanceof Number number)) {
                    throw exception(AI_PARAM_UNSUPPORTED);
                }
                numeric = number.doubleValue();
                if (numeric.isNaN() || numeric.isInfinite()) {
                    throw exception(AI_PARAM_UNSUPPORTED);
                }
                if ("int".equals(type) && numeric != Math.rint(numeric)) {
                    throw exception(AI_PARAM_UNSUPPORTED);
                }
                normalized = "int".equals(type) ? String.valueOf(numeric.longValue()) : String.valueOf(numeric);
            }
            case "boolean" -> {
                if (!(value instanceof Boolean bool)) {
                    throw exception(AI_PARAM_UNSUPPORTED);
                }
                normalized = String.valueOf(bool);
            }
            case "array", "object" -> {
                return;
            }
            default -> throw exception(AI_PARAM_UNSUPPORTED);
        }

        if (spec.allowedValues() != null && spec.allowedValues().contains(normalized)) {
            return;
        }
        if (numeric != null) {
            boolean hasRange = spec.minValue() != null || spec.maxValue() != null;
            if (hasRange) {
                if (spec.minValue() != null && numeric < spec.minValue()) {
                    throw exception(AI_PARAM_UNSUPPORTED);
                }
                if (spec.maxValue() != null && numeric > spec.maxValue()) {
                    throw exception(AI_PARAM_UNSUPPORTED);
                }
                return;
            }
            if (spec.allowedValues() != null) {
                throw exception(AI_PARAM_UNSUPPORTED);
            }
            return;
        }
        if (spec.allowedValues() != null && !spec.allowedValues().contains(normalized)) {
            throw exception(AI_PARAM_UNSUPPORTED);
        }
    }

    private void validatePrompt(ModelCapability capability, String promptSnapshot) {
        if (StrUtil.isBlank(promptSnapshot)) {
            if (capability.promptRequired()) {
                throw exception(AI_PARAM_UNSUPPORTED);
            }
            return;
        }
        if (capability.promptMaxLength() != null && promptSnapshot.length() > capability.promptMaxLength()) {
            throw exception(AI_PARAM_UNSUPPORTED);
        }
    }

    private void validateRefRoles(ModelCapability capability, List<String> refRoles) {
        List<String> roles = refRoles == null ? List.of() : refRoles;
        if (capability.kind() == ModelCapability.Kind.VIDEO_REFERENCE && roles.isEmpty()) {
            throw exception(AI_PARAM_UNSUPPORTED);
        }
        Map<String, ModelCapability.RefRoleSpec> declared = new LinkedHashMap<>();
        for (ModelCapability.RefRoleSpec roleSpec : capability.refRoles()) {
            declared.put(roleSpec.role(), roleSpec);
        }
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String role : roles) {
            ModelCapability.RefRoleSpec roleSpec = declared.get(role);
            if (roleSpec == null) {
                throw exception(AI_PARAM_UNSUPPORTED);
            }
            int count = counts.merge(role, 1, Integer::sum);
            if (count > roleSpec.maxCount()) {
                throw exception(AI_PARAM_UNSUPPORTED);
            }
        }
        if (capability.allowedRefCombos() != null && !roles.isEmpty()) {
            Set<String> actual = new HashSet<>(counts.keySet());
            boolean allowed = capability.allowedRefCombos().stream()
                    .map(HashSet::new)
                    .anyMatch(combo -> combo.equals(actual));
            if (!allowed) {
                throw exception(AI_PARAM_UNSUPPORTED);
            }
        } else if (capability.allowedRefCombos() != null && roles.isEmpty()
                && capability.allowedRefCombos().stream().noneMatch(List::isEmpty)) {
            throw exception(AI_PARAM_UNSUPPORTED);
        }
        if (capability.requireAnyOfRoles() != null) {
            boolean satisfied = capability.requireAnyOfRoles().stream().anyMatch(counts::containsKey);
            if (!satisfied) {
                throw exception(AI_PARAM_UNSUPPORTED);
            }
        }
    }

}
