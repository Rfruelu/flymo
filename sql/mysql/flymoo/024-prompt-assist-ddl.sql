-- 033 LLM 提示词辅助扩写：扩写调用计入现有 AI 调用账本，不改变生成任务计费语义
-- PROMPT_ASSIST 等非生成任务调用无关联 task_id，允许为 NULL；既有按 task_id 聚合的计费查询不受影响

ALTER TABLE `flymoo_ai_generation_call`
  MODIFY COLUMN `task_id` bigint NULL DEFAULT NULL COMMENT '关联生成任务 ID；提示词辅助扩写等非任务调用为 NULL';
