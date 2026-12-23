-- 030 多租户唯一键修正：业务唯一性按租户隔离，避免不同租户使用相同业务单号/请求号/样衣编码互相冲突
-- 幂等：先按 information_schema 判断旧全局索引与租户级新索引是否存在，可重复执行

-- flymoo_launch_process: uk_business_key -> uk_tenant_business_key
SET @idx_exists = (SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_launch_process' AND INDEX_NAME = 'uk_business_key');
SET @ddl = IF(@idx_exists > 0, 'ALTER TABLE `flymoo_launch_process` DROP INDEX `uk_business_key`', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @idx_exists = (SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_launch_process' AND INDEX_NAME = 'uk_tenant_business_key');
SET @ddl = IF(@idx_exists = 0, 'ALTER TABLE `flymoo_launch_process` ADD UNIQUE KEY `uk_tenant_business_key` (`tenant_id`, `business_key`)', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- flymoo_ai_generation_task: uk_request_id -> uk_tenant_request_id
SET @idx_exists = (SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_ai_generation_task' AND INDEX_NAME = 'uk_request_id');
SET @ddl = IF(@idx_exists > 0, 'ALTER TABLE `flymoo_ai_generation_task` DROP INDEX `uk_request_id`', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @idx_exists = (SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_ai_generation_task' AND INDEX_NAME = 'uk_tenant_request_id');
SET @ddl = IF(@idx_exists = 0, 'ALTER TABLE `flymoo_ai_generation_task` ADD UNIQUE KEY `uk_tenant_request_id` (`tenant_id`, `request_id`)', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- flymoo_ai_generation_call: uk_call_idempotency -> uk_tenant_call_idempotency
SET @idx_exists = (SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_ai_generation_call' AND INDEX_NAME = 'uk_call_idempotency');
SET @ddl = IF(@idx_exists > 0, 'ALTER TABLE `flymoo_ai_generation_call` DROP INDEX `uk_call_idempotency`', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @idx_exists = (SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_ai_generation_call' AND INDEX_NAME = 'uk_tenant_call_idempotency');
SET @ddl = IF(@idx_exists = 0, 'ALTER TABLE `flymoo_ai_generation_call` ADD UNIQUE KEY `uk_tenant_call_idempotency` (`tenant_id`, `idempotency_key`)', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- flymoo_ai_generation_plan: uk_plan_request_id -> uk_tenant_plan_request_id
SET @idx_exists = (SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_ai_generation_plan' AND INDEX_NAME = 'uk_plan_request_id');
SET @ddl = IF(@idx_exists > 0, 'ALTER TABLE `flymoo_ai_generation_plan` DROP INDEX `uk_plan_request_id`', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @idx_exists = (SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_ai_generation_plan' AND INDEX_NAME = 'uk_tenant_plan_request_id');
SET @ddl = IF(@idx_exists = 0, 'ALTER TABLE `flymoo_ai_generation_plan` ADD UNIQUE KEY `uk_tenant_plan_request_id` (`tenant_id`, `request_id`)', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- flymoo_sample: uk_sample_code -> uk_tenant_sample_code
SET @idx_exists = (SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_sample' AND INDEX_NAME = 'uk_sample_code');
SET @ddl = IF(@idx_exists > 0, 'ALTER TABLE `flymoo_sample` DROP INDEX `uk_sample_code`', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @idx_exists = (SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_sample' AND INDEX_NAME = 'uk_tenant_sample_code');
SET @ddl = IF(@idx_exists = 0, 'ALTER TABLE `flymoo_sample` ADD UNIQUE KEY `uk_tenant_sample_code` (`tenant_id`, `sample_code`)', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- flymoo_sample_inventory: uk_inventory_no -> uk_tenant_inventory_no
SET @idx_exists = (SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_sample_inventory' AND INDEX_NAME = 'uk_inventory_no');
SET @ddl = IF(@idx_exists > 0, 'ALTER TABLE `flymoo_sample_inventory` DROP INDEX `uk_inventory_no`', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @idx_exists = (SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_sample_inventory' AND INDEX_NAME = 'uk_tenant_inventory_no');
SET @ddl = IF(@idx_exists = 0, 'ALTER TABLE `flymoo_sample_inventory` ADD UNIQUE KEY `uk_tenant_inventory_no` (`tenant_id`, `inventory_no`)', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
