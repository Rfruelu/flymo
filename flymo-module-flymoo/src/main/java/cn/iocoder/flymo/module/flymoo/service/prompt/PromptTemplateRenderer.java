package cn.iocoder.flymo.module.flymoo.service.prompt;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptVariableDTO;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static cn.iocoder.flymo.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_PROMPT_VARIABLE_MISSING;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.PROMPT_VARIABLE_INVALID;

/**
 * 提示词模板变量校验与渲染（{{name}} 占位符）
 */
public final class PromptTemplateRenderer {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{\\s*([A-Za-z0-9_]+)\\s*\\}\\}");
    private static final Pattern VAR_NAME = Pattern.compile("[A-Za-z0-9_]+");
    public static final Pattern TEMPLATE_CODE = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    private PromptTemplateRenderer() {
    }

    /**
     * 校验变量定义：名称合法且不重复
     */
    public static void validateVariables(List<PromptVariableDTO> variables) {
        if (variables == null || variables.isEmpty()) {
            return;
        }
        Set<String> seen = new HashSet<>();
        for (PromptVariableDTO variable : variables) {
            String name = variable == null ? null : variable.getName();
            if (StrUtil.isBlank(name) || !VAR_NAME.matcher(name.trim()).matches()) {
                throw exception(PROMPT_VARIABLE_INVALID, StrUtil.blankToDefault(name, "<空>"));
            }
            if (!seen.add(name.trim())) {
                throw exception(PROMPT_VARIABLE_INVALID, "变量名重复：" + name.trim());
            }
        }
    }

    /**
     * 解析变量值：请求值优先，其次默认值；必填缺失一次性收集并抛出
     */
    public static Map<String, String> resolveVariables(List<PromptVariableDTO> defs, Map<String, String> provided) {
        Map<String, String> resolved = new LinkedHashMap<>();
        if (defs == null || defs.isEmpty()) {
            return resolved;
        }
        List<String> missing = new ArrayList<>();
        for (PromptVariableDTO def : defs) {
            String name = def.getName().trim();
            String value = provided != null ? provided.get(name) : null;
            if (StrUtil.isBlank(value)) {
                value = def.getDefaultValue();
            }
            value = StrUtil.trimToEmpty(value);
            if (StrUtil.isBlank(value) && Boolean.TRUE.equals(def.getRequired())) {
                missing.add(name);
            }
            resolved.put(name, value);
        }
        if (!missing.isEmpty()) {
            throw exception(AI_PROMPT_VARIABLE_MISSING, String.join(", ", missing));
        }
        return resolved;
    }

    /**
     * 渲染：仅替换已声明变量；未声明的占位符保持原文（兼容旧模板）
     */
    public static String render(String template, List<PromptVariableDTO> defs, Map<String, String> resolved) {
        String text = StrUtil.nullToEmpty(template);
        if (defs == null || defs.isEmpty() || StrUtil.isEmpty(text)) {
            return text;
        }
        Matcher matcher = PLACEHOLDER.matcher(text);
        StringBuffer sb = new StringBuffer();
        while (matcher.find()) {
            String name = matcher.group(1);
            String replacement = resolved.containsKey(name) ? resolved.get(name) : matcher.group(0);
            matcher.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

}
