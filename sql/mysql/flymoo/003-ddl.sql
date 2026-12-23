-- 003 组件输出落库：节点输出表（详设 §3.4）+ 任务记录表 form_data 快照列
-- 幂等：CREATE TABLE IF NOT EXISTS；ALTER 走 information_schema 守卫，可重复执行

CREATE TABLE IF NOT EXISTS `flymoo_launch_node_output` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
  `process_id` bigint NOT NULL COMMENT '上新流程业务主表 ID',
  `node_code` varchar(64) NOT NULL DEFAULT '' COMMENT '来源节点编码',
  `style_id` bigint NOT NULL DEFAULT 0 COMMENT '款式 ID；0 = 流程级（全部款式）',
  `output_code` varchar(64) NOT NULL DEFAULT '' COMMENT '组件输出编码，如 images',
  `data_type` varchar(32) NOT NULL DEFAULT '' COMMENT '数据类型，如 ImageAsset[]',
  `content` json NULL COMMENT '输出内容 JSON（ImageAsset[] 等）',
  `task_id` varchar(64) NOT NULL DEFAULT '' COMMENT '来源任务 ID（追溯）',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_process_node_style_output` (`process_id`, `node_code`, `style_id`, `output_code`)
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '上新节点输出表（组件输出自动汇总，随表单保存覆盖）';

-- form_data 列守卫：已存在则跳过，保证脚本可重复执行
SET @col_exists = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_launch_task_record' AND COLUMN_NAME = 'form_data');
SET @ddl = IF(@col_exists = 0,
  'ALTER TABLE `flymoo_launch_task_record` ADD COLUMN `form_data` json NULL COMMENT ''formcreate 表单数据快照'' AFTER `attachments`',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;