package cn.iocoder.flymo.module.flymoo.service.task;

import java.util.Map;

/**
 * 视觉需求单：结构化字段校验、解析与提示词变量暴露
 */
public interface LaunchRequirementService {

    /**
     * 校验任务提交的视觉需求单字段；旧流程实例缺字段直接放行
     */
    void validateFormData(Map<String, Object> formData);

    /**
     * 汇总流程内各节点已提交的结构化需求单字段为提示词变量（含字段原名与规范别名）
     */
    Map<String, String> getPromptVariables(Long processId);

    /**
     * 需求单变量作为默认值，请求显式传入的非空变量优先
     */
    Map<String, String> resolveWithDefaults(Long processId, Map<String, String> provided);

}
