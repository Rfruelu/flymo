-- 031 项目更名存量迁移：flymoo_* -> flymo_*，并同步菜单权限/路由/组件名
-- 适用：已在旧命名下初始化过的数据库；新库直接按 000~030 执行后本脚本为幂等空操作
-- 注意：Flowable 旧流程定义/运行实例的 processDefinitionKey 无法安全 SQL 改名，需重新部署 BPMN 后新建实例

SET @old_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_launch_process');
SET @new_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymo_launch_process');
SET @ddl = IF(@old_exists > 0 AND @new_exists = 0, 'RENAME TABLE `flymoo_launch_process` TO `flymo_launch_process`', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @old_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_launch_style');
SET @new_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymo_launch_style');
SET @ddl = IF(@old_exists > 0 AND @new_exists = 0, 'RENAME TABLE `flymoo_launch_style` TO `flymo_launch_style`', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @old_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_launch_task_record');
SET @new_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymo_launch_task_record');
SET @ddl = IF(@old_exists > 0 AND @new_exists = 0, 'RENAME TABLE `flymoo_launch_task_record` TO `flymo_launch_task_record`', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @old_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_launch_node_output');
SET @new_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymo_launch_node_output');
SET @ddl = IF(@old_exists > 0 AND @new_exists = 0, 'RENAME TABLE `flymoo_launch_node_output` TO `flymo_launch_node_output`', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @old_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_launch_node_plan');
SET @new_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymo_launch_node_plan');
SET @ddl = IF(@old_exists > 0 AND @new_exists = 0, 'RENAME TABLE `flymoo_launch_node_plan` TO `flymo_launch_node_plan`', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @old_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_material_category');
SET @new_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymo_material_category');
SET @ddl = IF(@old_exists > 0 AND @new_exists = 0, 'RENAME TABLE `flymoo_material_category` TO `flymo_material_category`', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @old_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_material');
SET @new_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymo_material');
SET @ddl = IF(@old_exists > 0 AND @new_exists = 0, 'RENAME TABLE `flymoo_material` TO `flymo_material`', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @old_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_prompt_category');
SET @new_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymo_prompt_category');
SET @ddl = IF(@old_exists > 0 AND @new_exists = 0, 'RENAME TABLE `flymoo_prompt_category` TO `flymo_prompt_category`', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @old_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_prompt');
SET @new_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymo_prompt');
SET @ddl = IF(@old_exists > 0 AND @new_exists = 0, 'RENAME TABLE `flymoo_prompt` TO `flymo_prompt`', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @old_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_ai_generation_task');
SET @new_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymo_ai_generation_task');
SET @ddl = IF(@old_exists > 0 AND @new_exists = 0, 'RENAME TABLE `flymoo_ai_generation_task` TO `flymo_ai_generation_task`', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @old_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_ai_generation_call');
SET @new_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymo_ai_generation_call');
SET @ddl = IF(@old_exists > 0 AND @new_exists = 0, 'RENAME TABLE `flymoo_ai_generation_call` TO `flymo_ai_generation_call`', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @old_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_ai_generation_plan');
SET @new_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymo_ai_generation_plan');
SET @ddl = IF(@old_exists > 0 AND @new_exists = 0, 'RENAME TABLE `flymoo_ai_generation_plan` TO `flymo_ai_generation_plan`', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @old_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_ai_generation_plan_item');
SET @new_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymo_ai_generation_plan_item');
SET @ddl = IF(@old_exists > 0 AND @new_exists = 0, 'RENAME TABLE `flymoo_ai_generation_plan_item` TO `flymo_ai_generation_plan_item`', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @old_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_ai_generation_candidate');
SET @new_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymo_ai_generation_candidate');
SET @ddl = IF(@old_exists > 0 AND @new_exists = 0, 'RENAME TABLE `flymoo_ai_generation_candidate` TO `flymo_ai_generation_candidate`', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @old_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_launch_platform_review');
SET @new_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymo_launch_platform_review');
SET @ddl = IF(@old_exists > 0 AND @new_exists = 0, 'RENAME TABLE `flymoo_launch_platform_review` TO `flymo_launch_platform_review`', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @old_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_sample');
SET @new_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymo_sample');
SET @ddl = IF(@old_exists > 0 AND @new_exists = 0, 'RENAME TABLE `flymoo_sample` TO `flymo_sample`', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @old_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_sample_flow');
SET @new_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymo_sample_flow');
SET @ddl = IF(@old_exists > 0 AND @new_exists = 0, 'RENAME TABLE `flymoo_sample_flow` TO `flymo_sample_flow`', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @old_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_sample_inventory');
SET @new_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymo_sample_inventory');
SET @ddl = IF(@old_exists > 0 AND @new_exists = 0, 'RENAME TABLE `flymoo_sample_inventory` TO `flymo_sample_inventory`', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @old_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_sample_inventory_item');
SET @new_exists = (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymo_sample_inventory_item');
SET @ddl = IF(@old_exists > 0 AND @new_exists = 0, 'RENAME TABLE `flymoo_sample_inventory_item` TO `flymo_sample_inventory_item`', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 同步 system_menu 中旧权限标识、路由路径、前端组件名
UPDATE `system_menu` SET
  `permission` = REPLACE(`permission`, 'flymoo:', 'flymo:'),
  `path` = REPLACE(`path`, 'flymoo', 'flymo'),
  `component` = REPLACE(REPLACE(`component`, 'flymoo', 'flymo'), 'Flymoo', 'Flymo')
WHERE `permission` LIKE 'flymoo:%' OR `path` LIKE '%flymoo%' OR `component` LIKE '%flymoo%' OR `component` LIKE '%Flymoo%';

UPDATE `system_menu` SET `name` = '飞牛服装' WHERE `id` = 26001 AND `name` = '飞飞牛';
