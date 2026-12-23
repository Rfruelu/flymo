-- 032 提示词模板变量与版本化：flymoo_prompt 扩展 + 任务/计划项快照元数据
-- 模板行不可变：同一 template_code 编辑时新增一行，version 递增；历史行保留给旧任务快照还原
-- 幂等：所有 ADD COLUMN / ADD KEY 均通过 information_schema 守卫，可重复执行

-- flymoo_prompt
SET @col_exists = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_prompt' AND COLUMN_NAME = 'template_code');
SET @ddl = IF(@col_exists = 0,
  'ALTER TABLE `flymoo_prompt` ADD COLUMN `template_code` varchar(64) NOT NULL DEFAULT '''' COMMENT ''模板编码（同一编码对应多版本）'' AFTER `category_id`',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_prompt' AND COLUMN_NAME = 'version');
SET @ddl = IF(@col_exists = 0,
  'ALTER TABLE `flymoo_prompt` ADD COLUMN `version` int NOT NULL DEFAULT 1 COMMENT ''版本号（同模板编码从 1 递增，行不可变）'' AFTER `template_code`',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_prompt' AND COLUMN_NAME = 'negative_prompt');
SET @ddl = IF(@col_exists = 0,
  'ALTER TABLE `flymoo_prompt` ADD COLUMN `negative_prompt` text NULL COMMENT ''负面提示词'' AFTER `user_prompt`',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_prompt' AND COLUMN_NAME = 'variables');
SET @ddl = IF(@col_exists = 0,
  'ALTER TABLE `flymoo_prompt` ADD COLUMN `variables` text NULL COMMENT ''变量定义 JSON 数组 [{name,label,required,defaultValue}]'' AFTER `negative_prompt`',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_prompt' AND COLUMN_NAME = 'target_node');
SET @ddl = IF(@col_exists = 0,
  'ALTER TABLE `flymoo_prompt` ADD COLUMN `target_node` varchar(64) NOT NULL DEFAULT '''' COMMENT ''目标节点编码（展示元数据）'' AFTER `variables`',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_prompt' AND COLUMN_NAME = 'model_capability');
SET @ddl = IF(@col_exists = 0,
  'ALTER TABLE `flymoo_prompt` ADD COLUMN `model_capability` varchar(64) NOT NULL DEFAULT '''' COMMENT ''模型能力标签（展示元数据）'' AFTER `target_node`',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @idx_exists = (SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_prompt' AND INDEX_NAME = 'idx_template_version');
SET @ddl = IF(@idx_exists = 0,
  'ALTER TABLE `flymoo_prompt` ADD KEY `idx_template_version` (`template_code`, `version`)',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

UPDATE `flymoo_prompt` SET `template_code` = CONCAT('TPL', `id`) WHERE `template_code` = '';

-- flymoo_ai_generation_task
SET @col_exists = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_ai_generation_task' AND COLUMN_NAME = 'prompt_template_code');
SET @ddl = IF(@col_exists = 0,
  'ALTER TABLE `flymoo_ai_generation_task` ADD COLUMN `prompt_template_code` varchar(64) NOT NULL DEFAULT '''' COMMENT ''提示词模板编码快照'' AFTER `prompt_id`',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_ai_generation_task' AND COLUMN_NAME = 'prompt_version');
SET @ddl = IF(@col_exists = 0,
  'ALTER TABLE `flymoo_ai_generation_task` ADD COLUMN `prompt_version` int NOT NULL DEFAULT 0 COMMENT ''提示词模板版本快照（0=手填）'' AFTER `prompt_template_code`',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_ai_generation_task' AND COLUMN_NAME = 'prompt_variables');
SET @ddl = IF(@col_exists = 0,
  'ALTER TABLE `flymoo_ai_generation_task` ADD COLUMN `prompt_variables` text NULL COMMENT ''提示词变量值快照 JSON'' AFTER `prompt_version`',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_ai_generation_task' AND COLUMN_NAME = 'prompt_negative_prompt');
SET @ddl = IF(@col_exists = 0,
  'ALTER TABLE `flymoo_ai_generation_task` ADD COLUMN `prompt_negative_prompt` text NULL COMMENT ''提示词负面词快照'' AFTER `prompt_variables`',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- flymoo_ai_generation_plan_item
SET @col_exists = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_ai_generation_plan_item' AND COLUMN_NAME = 'prompt_template_code');
SET @ddl = IF(@col_exists = 0,
  'ALTER TABLE `flymoo_ai_generation_plan_item` ADD COLUMN `prompt_template_code` varchar(64) NOT NULL DEFAULT '''' COMMENT ''提示词模板编码快照（手填/旧计划为空）'' AFTER `prompt_id`',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_ai_generation_plan_item' AND COLUMN_NAME = 'prompt_version');
SET @ddl = IF(@col_exists = 0,
  'ALTER TABLE `flymoo_ai_generation_plan_item` ADD COLUMN `prompt_version` int NOT NULL DEFAULT 0 COMMENT ''提示词模板版本快照（0=手填）'' AFTER `prompt_template_code`',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_ai_generation_plan_item' AND COLUMN_NAME = 'prompt_variables');
SET @ddl = IF(@col_exists = 0,
  'ALTER TABLE `flymoo_ai_generation_plan_item` ADD COLUMN `prompt_variables` text NULL COMMENT ''提示词变量值快照 JSON'' AFTER `prompt_version`',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_ai_generation_plan_item' AND COLUMN_NAME = 'prompt_negative_prompt');
SET @ddl = IF(@col_exists = 0,
  'ALTER TABLE `flymoo_ai_generation_plan_item` ADD COLUMN `prompt_negative_prompt` text NULL COMMENT ''提示词负面词快照'' AFTER `prompt_variables`',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
