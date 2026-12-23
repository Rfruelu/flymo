-- 026 工单 037：批量矩阵与计划扩展（矩阵配置、条目矩阵取值、批次项数阈值与二次审批、计划账本索引）
-- 执行前提：020-p0-ddl.sql 已执行
-- 幂等：ALTER 走 information_schema 守卫，可重复执行

SET @col_exists = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_ai_generation_plan' AND COLUMN_NAME = 'secondary_approved_by');
SET @ddl = IF(@col_exists = 0,
  'ALTER TABLE `flymoo_ai_generation_plan` ADD COLUMN `secondary_approved_by` bigint NULL DEFAULT NULL COMMENT ''二次审批人'' AFTER `approved_at`',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_ai_generation_plan' AND COLUMN_NAME = 'secondary_approved_at');
SET @ddl = IF(@col_exists = 0,
  'ALTER TABLE `flymoo_ai_generation_plan` ADD COLUMN `secondary_approved_at` datetime NULL DEFAULT NULL COMMENT ''二次审批时间'' AFTER `secondary_approved_by`',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_ai_generation_plan' AND COLUMN_NAME = 'item_count');
SET @ddl = IF(@col_exists = 0,
  'ALTER TABLE `flymoo_ai_generation_plan` ADD COLUMN `item_count` int NOT NULL DEFAULT 0 COMMENT ''矩阵展开后的计划条目数'' AFTER `secondary_approved_at`',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_ai_generation_plan' AND COLUMN_NAME = 'approval_threshold');
SET @ddl = IF(@col_exists = 0,
  'ALTER TABLE `flymoo_ai_generation_plan` ADD COLUMN `approval_threshold` int NOT NULL DEFAULT 0 COMMENT ''生成计划审批阈值（超过需二次审批）'' AFTER `item_count`',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_ai_generation_plan' AND COLUMN_NAME = 'requires_secondary_approval');
SET @ddl = IF(@col_exists = 0,
  'ALTER TABLE `flymoo_ai_generation_plan` ADD COLUMN `requires_secondary_approval` bit(1) NOT NULL DEFAULT b''0'' COMMENT ''是否超阈值需二次审批'' AFTER `approval_threshold`',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_ai_generation_plan' AND COLUMN_NAME = 'matrix_config');
SET @ddl = IF(@col_exists = 0,
  'ALTER TABLE `flymoo_ai_generation_plan` ADD COLUMN `matrix_config` json NULL DEFAULT NULL COMMENT ''批量矩阵维度与取值配置'' AFTER `requires_secondary_approval`',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_ai_generation_plan_item' AND COLUMN_NAME = 'matrix_values');
SET @ddl = IF(@col_exists = 0,
  'ALTER TABLE `flymoo_ai_generation_plan_item` ADD COLUMN `matrix_values` json NULL DEFAULT NULL COMMENT ''条目对应的矩阵维度取值'' AFTER `request_fingerprint`',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @idx_exists = (SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_ai_generation_call' AND INDEX_NAME = 'idx_call_plan');
SET @ddl = IF(@idx_exists = 0,
  'ALTER TABLE `flymoo_ai_generation_call` ADD KEY `idx_call_plan` (`plan_id`)',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
