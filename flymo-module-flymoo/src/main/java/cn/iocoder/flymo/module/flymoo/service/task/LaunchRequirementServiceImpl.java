package cn.iocoder.flymo.module.flymoo.service.task;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchNodeOutputDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchTaskRecordDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchNodeOutputMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchTaskRecordMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.flymo.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.REQUIREMENT_FIELD_INVALID;

@Service
public class LaunchRequirementServiceImpl implements LaunchRequirementService {

    static final int MAX_TEXT_LENGTH = 2000;

    /**
     * 结构化字段 → 提示词规范变量名（字段原名同时暴露，模板可任选其一）
     */
    private static final Map<String, String> FIELD_TO_VARIABLE = Map.of(
            "personaRole", "persona_role",
            "sceneDesc", "scene",
            "actionDesc", "action",
            "compositionDesc", "composition",
            "colorList", "color_list",
            "stylingNote", "styling",
            "storyboardDraft", "storyboard",
            "storyboardDuration", "storyboard_duration",
            "scriptText", "script");

    @Resource
    private LaunchTaskRecordMapper recordMapper;

    @Resource
    private LaunchNodeOutputMapper nodeOutputMapper;

    @Override
    public void validateFormData(Map<String, Object> formData) {
        if (formData == null || formData.isEmpty()) {
            return;
        }
        for (String field : FIELD_TO_VARIABLE.keySet()) {
            Object value = formData.get(field);
            if (value == null) {
                continue;
            }
            if (!(value instanceof String text)) {
                throw exception(REQUIREMENT_FIELD_INVALID, field + " 必须为文本");
            }
            if (text.trim().length() > MAX_TEXT_LENGTH) {
                throw exception(REQUIREMENT_FIELD_INVALID, field + " 不能超过 " + MAX_TEXT_LENGTH + " 字");
            }
        }
    }

    @Override
    public Map<String, String> getPromptVariables(Long processId) {
        if (processId == null) {
            return Map.of();
        }
        Map<String, String> variables = new LinkedHashMap<>();
        List<LaunchTaskRecordDO> records = recordMapper.selectListByProcessIdOrderById(processId);
        for (LaunchTaskRecordDO record : records) {
            collectFormData(record.getFormData(), variables);
        }
        List<LaunchNodeOutputDO> outputs = nodeOutputMapper.selectListByProcessIdOrderById(processId);
        for (LaunchNodeOutputDO output : outputs) {
            String alias = FIELD_TO_VARIABLE.get(output.getOutputCode());
            if (alias == null || output.getContent() == null) {
                continue;
            }
            if (output.getContent() instanceof String text) {
                putNonBlank(variables, output.getOutputCode(), alias, text);
            }
        }
        return variables;
    }

    @Override
    public Map<String, String> resolveWithDefaults(Long processId, Map<String, String> provided) {
        Map<String, String> requirement = getPromptVariables(processId);
        if (requirement.isEmpty()) {
            return provided;
        }
        Map<String, String> merged = new LinkedHashMap<>(requirement);
        if (provided != null) {
            provided.forEach((key, value) -> {
                if (StrUtil.isNotBlank(value)) {
                    merged.put(key, value);
                }
            });
        }
        return merged;
    }

    private void collectFormData(Map<String, Object> formData, Map<String, String> variables) {
        if (formData == null || formData.isEmpty()) {
            return;
        }
        FIELD_TO_VARIABLE.forEach((field, alias) -> {
            Object value = formData.get(field);
            if (value instanceof String text) {
                putNonBlank(variables, field, alias, text);
            }
        });
    }

    private void putNonBlank(Map<String, String> variables, String field, String alias, String text) {
        if (StrUtil.isBlank(text)) {
            return;
        }
        variables.put(field, text);
        variables.put(alias, text);
    }

}
