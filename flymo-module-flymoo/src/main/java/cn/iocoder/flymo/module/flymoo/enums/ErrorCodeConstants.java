package cn.iocoder.flymo.module.flymoo.enums;

import cn.iocoder.flymo.framework.common.exception.ErrorCode;

/**
 * flymoo 模块错误码（1-021-xxx-xxx）
 *
 * 段位说明：基座 CRM 已占用 1-020，flymoo 使用 1-021（详设 §8.1 / §10.5）。
 */
public interface ErrorCodeConstants {

    // ========== 流程 1-021-001-xxx ==========
    ErrorCode LAUNCH_PROCESS_NOT_EXISTS = new ErrorCode(1_021_001_001, "上新流程不存在");
    ErrorCode LAUNCH_PROCESS_ALREADY_TERMINATED = new ErrorCode(1_021_001_002, "上新流程已终止");
    ErrorCode MANUAL_BRANCH_ALREADY_STARTED = new ErrorCode(1_021_001_003, "手动页面支线已启动");
    ErrorCode MANUAL_BRANCH_NODE_NOT_ALLOWED = new ErrorCode(1_021_001_004, "当前节点不允许启动手动支线");
    ErrorCode RESHOOT_NODE_INVALID = new ErrorCode(1_021_001_005, "当前任务不是可补拍的 AI 图片生成节点");
    ErrorCode LAUNCH_TERMINATE_EVENT_NOT_EXISTS = new ErrorCode(1_021_001_006, "当前流程版本不支持事件子流程终止");
    ErrorCode LAUNCH_PROCESS_ASSIGNEE_KEY_INVALID = new ErrorCode(1_021_001_007, "办理人变量名不合法：{}");

    // ========== 任务 1-021-002-xxx ==========
    ErrorCode TASK_NOT_EXISTS = new ErrorCode(1_021_002_001, "任务不存在");
    ErrorCode TASK_ALREADY_COMPLETED = new ErrorCode(1_021_002_002, "任务已办理");
    ErrorCode TASK_DECISION_INVALID = new ErrorCode(1_021_002_003, "决定值不合法");
    ErrorCode TASK_NO_PERMISSION = new ErrorCode(1_021_002_004, "无权办理该任务");
    ErrorCode TASK_FROZEN = new ErrorCode(1_021_002_005, "视频未审核通过，上新任务冻结中");
    ErrorCode TASK_COMMENT_REQUIRED = new ErrorCode(1_021_002_006, "审核意见不能为空");
    ErrorCode TASK_PROCESSING = new ErrorCode(1_021_002_007, "任务处理中，请勿重复提交");
    ErrorCode PAGE_REWORK_ROUTE_INVALID = new ErrorCode(1_021_002_008, "整改路线不合法，请从四条可选路线中选择");
    ErrorCode REQUIREMENT_FIELD_INVALID = new ErrorCode(1_021_002_009, "视觉需求单字段不合法：{}");
    ErrorCode TRIGGER_TASK_PROCESS_MISMATCH = new ErrorCode(1_021_002_010, "任务不属于当前流程实例");

    // ========== 节点数据 1-021-003-xxx ==========
    ErrorCode NODE_OUTPUT_NOT_EXISTS = new ErrorCode(1_021_003_001, "引用的节点输出不存在");
    ErrorCode OUTPUT_TYPE_MISMATCH = new ErrorCode(1_021_003_002, "引用输出类型不匹配");
    ErrorCode STYLE_CONFIRM_NODE_INVALID = new ErrorCode(1_021_003_003, "仅静物拍摄节点可确认款式");
    ErrorCode STYLE_DUPLICATE = new ErrorCode(1_021_003_004, "同一流程内款号和颜色不能重复");

    // ========== 素材 1-021-004-xxx ==========
    ErrorCode MATERIAL_CATEGORY_NOT_EXISTS = new ErrorCode(1_021_004_001, "素材分类不存在");
    ErrorCode MATERIAL_CATEGORY_HAS_MATERIAL = new ErrorCode(1_021_004_002, "分类下存在素材，不能删除");
    ErrorCode MATERIAL_NOT_EXISTS = new ErrorCode(1_021_004_003, "素材不存在");
    ErrorCode MATERIAL_CATEGORY_NAME_DUPLICATE = new ErrorCode(1_021_004_004, "素材分类名称已存在");

    // ========== 提示词 1-021-005-xxx ==========
    ErrorCode PROMPT_CATEGORY_NOT_EXISTS = new ErrorCode(1_021_005_001, "提示词类别不存在");
    ErrorCode PROMPT_CATEGORY_HAS_PROMPT = new ErrorCode(1_021_005_002, "类别下存在提示词，不能删除");
    ErrorCode PROMPT_NOT_EXISTS = new ErrorCode(1_021_005_003, "提示词不存在");
    ErrorCode PROMPT_TEMPLATE_CODE_INVALID = new ErrorCode(1_021_005_004, "模板编码不能为空且只能包含字母、数字、下划线、短横线（最多 64 位）");
    ErrorCode PROMPT_VARIABLE_INVALID = new ErrorCode(1_021_005_005, "模板变量定义不合法：{}");
    ErrorCode PROMPT_TEMPLATE_CODE_IMMUTABLE = new ErrorCode(1_021_005_006, "模板编码不可修改，请新建模板");

    // ========== AI 生成 1-021-006-xxx ==========
    ErrorCode AI_TASK_NOT_EXISTS = new ErrorCode(1_021_006_001, "AI 生成任务不存在");
    ErrorCode AI_TASK_STATUS_INVALID = new ErrorCode(1_021_006_002, "AI 任务状态不允许该操作");
    ErrorCode AI_MODEL_NOT_EXISTS = new ErrorCode(1_021_006_003, "AI 模型不存在或已停用");
    ErrorCode AI_SUBMIT_FAILED = new ErrorCode(1_021_006_004, "AI 生成提交失败");
    ErrorCode AI_GENERATION_TIMEOUT = new ErrorCode(1_021_006_005, "AI 生成超时");
    ErrorCode AI_PARAM_UNSUPPORTED = new ErrorCode(1_021_006_006, "当前模型不支持该参数（如档位超出原生上限且超分不可用）");
    ErrorCode AI_UPSCALE_FAILED = new ErrorCode(1_021_006_007, "图片超分失败");
    ErrorCode AI_RETRY_CONFIRM_REQUIRED = new ErrorCode(1_021_006_008, "结果未知的任务需确认可能重复计费并填写原因后才能重试");
    ErrorCode AI_PLAN_NOT_EXISTS = new ErrorCode(1_021_006_009, "AI 生成计划不存在");
    ErrorCode AI_PLAN_STATUS_INVALID = new ErrorCode(1_021_006_010, "AI 生成计划状态不允许该操作");
    ErrorCode AI_PLAN_ITEM_NOT_EXISTS = new ErrorCode(1_021_006_011, "AI 生成计划项不存在");
    ErrorCode AI_PLAN_OVERWRITE_CONFIRM_REQUIRED = new ErrorCode(1_021_006_012, "覆盖已成功的计划项需显式确认");
    ErrorCode AI_PARAM_UNDECLARED = new ErrorCode(1_021_006_013, "生成请求包含模型能力矩阵未声明的参数：{}");
    ErrorCode AI_CANDIDATE_NOT_FOUND = new ErrorCode(1_021_006_014, "生成结果候选不存在");
    ErrorCode AI_CANDIDATE_STATUS_INVALID = new ErrorCode(1_021_006_015, "候选结果状态不允许该操作");
    ErrorCode AI_CANDIDATE_TASK_NOT_READY = new ErrorCode(1_021_006_016, "生成任务尚未成功，不能管理候选结果");
    ErrorCode AI_CANDIDATE_SCOPE_MISMATCH = new ErrorCode(1_021_006_017, "候选结果与任务不匹配");
    ErrorCode AI_CANDIDATE_NOT_SELECTED = new ErrorCode(1_021_006_018, "未选用生成结果，不能推进节点");
    ErrorCode AI_CANDIDATE_LEGACY_TASK = new ErrorCode(1_021_006_019, "历史任务无候选结果记录，请重新生成");
    ErrorCode AI_CANDIDATE_MATERIAL_MISMATCH = new ErrorCode(1_021_006_020, "精修素材与生成任务类型不匹配");
    ErrorCode AI_PROMPT_VARIABLE_MISSING = new ErrorCode(1_021_006_021, "缺少必填提示词变量：{}");
    ErrorCode AI_IMAGE_EDIT_FAILED = new ErrorCode(1_021_006_022, "图片编辑失败");
    ErrorCode AI_PLAN_MATRIX_INVALID = new ErrorCode(1_021_006_023, "生成计划矩阵不合法：{}");
    ErrorCode AI_PLAN_QUOTA_EXCEEDED = new ErrorCode(1_021_006_024, "生成计划条目数 {} 超过配额上限 {}");
    ErrorCode AI_PLAN_SECONDARY_APPROVAL_REQUIRED = new ErrorCode(1_021_006_025, "超过审批阈值的计划必须完成二次审批");

    // ========== 样衣 1-021-007-xxx ==========
    ErrorCode SAMPLE_NOT_EXISTS = new ErrorCode(1_021_007_001, "样衣不存在");
    ErrorCode SAMPLE_CODE_INVALID = new ErrorCode(1_021_007_002, "样衣编码不能为空且只能包含字母、数字、下划线、短横线（最多 64 位）");
    ErrorCode SAMPLE_CODE_DUPLICATE = new ErrorCode(1_021_007_003, "样衣编码已存在");
    ErrorCode SAMPLE_LOCATION_INVALID = new ErrorCode(1_021_007_004, "仓位编码不能为空且只能包含字母、数字、下划线、短横线（最多 64 位）");
    ErrorCode SAMPLE_STYLE_NOT_EXISTS = new ErrorCode(1_021_007_005, "关联款式不存在");
    ErrorCode SAMPLE_STYLE_MISMATCH = new ErrorCode(1_021_007_006, "款号或颜色与关联款式不一致");
    ErrorCode SAMPLE_STYLE_IMMUTABLE = new ErrorCode(1_021_007_007, "样衣关联款式不可修改");
    ErrorCode SAMPLE_TRANSITION_INVALID = new ErrorCode(1_021_007_008, "当前状态不允许该流转操作");
    ErrorCode SAMPLE_BORROWER_REQUIRED = new ErrorCode(1_021_007_009, "借出必须填写借用人");
    ErrorCode SAMPLE_DUE_TIME_REQUIRED = new ErrorCode(1_021_007_010, "借出必须填写预计归还时间");
    ErrorCode SAMPLE_RETURN_BOARD_REASON_REQUIRED = new ErrorCode(1_021_007_011, "退板必须填写原因");
    ErrorCode SAMPLE_RETURN_BOARD_DAYS_INVALID = new ErrorCode(1_021_007_012, "退板天数阈值必须大于 0");
    ErrorCode SAMPLE_SALES_CSV_INVALID = new ErrorCode(1_021_007_013, "销量规则 CSV 格式不合法：{}");
    ErrorCode SAMPLE_SALES_THRESHOLD_INVALID = new ErrorCode(1_021_007_014, "销量阈值不能小于 0");
    ErrorCode SAMPLE_INVENTORY_NOT_EXISTS = new ErrorCode(1_021_007_015, "盘点单不存在");
    ErrorCode SAMPLE_INVENTORY_CLOSED = new ErrorCode(1_021_007_016, "盘点单已完成，不能再操作");
    ErrorCode SAMPLE_INVENTORY_SAMPLE_NOT_IN = new ErrorCode(1_021_007_017, "样衣不在本次盘点范围内");
    ErrorCode SAMPLE_INVENTORY_DUPLICATE_SCAN = new ErrorCode(1_021_007_018, "该样衣本次盘点已录入");
}
