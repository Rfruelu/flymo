-- 020 P0：AI 付费调用账本、可追溯快照、生成计划与审批、失败项选择性重跑
-- 执行前提：008-ddl.sql 已执行
-- 幂等：ALTER 走 information_schema 守卫，CREATE TABLE IF NOT EXISTS，可重复执行

SET @col_exists = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_ai_generation_task' AND COLUMN_NAME = 'request_fingerprint');
SET @ddl = IF(@col_exists = 0,
  'ALTER TABLE `flymoo_ai_generation_task` ADD COLUMN `request_fingerprint` varchar(64) NOT NULL DEFAULT '''' COMMENT ''规范请求指纹（同参防重复计费）'' AFTER `next_poll_time`',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_ai_generation_task' AND COLUMN_NAME = 'plan_id');
SET @ddl = IF(@col_exists = 0,
  'ALTER TABLE `flymoo_ai_generation_task` ADD COLUMN `plan_id` bigint NULL DEFAULT NULL COMMENT ''所属生成计划 ID'' AFTER `request_fingerprint`',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_ai_generation_task' AND COLUMN_NAME = 'plan_item_id');
SET @ddl = IF(@col_exists = 0,
  'ALTER TABLE `flymoo_ai_generation_task` ADD COLUMN `plan_item_id` bigint NULL DEFAULT NULL COMMENT ''所属生成计划项 ID'' AFTER `plan_id`',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_ai_generation_task' AND COLUMN_NAME = 'retry_confirmed_by');
SET @ddl = IF(@col_exists = 0,
  'ALTER TABLE `flymoo_ai_generation_task` ADD COLUMN `retry_confirmed_by` bigint NULL DEFAULT NULL COMMENT ''结果未知人工重试确认人'' AFTER `plan_item_id`',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_ai_generation_task' AND COLUMN_NAME = 'retry_confirmed_at');
SET @ddl = IF(@col_exists = 0,
  'ALTER TABLE `flymoo_ai_generation_task` ADD COLUMN `retry_confirmed_at` datetime NULL DEFAULT NULL COMMENT ''结果未知人工重试确认时间'' AFTER `retry_confirmed_by`',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_ai_generation_task' AND COLUMN_NAME = 'retry_confirm_reason');
SET @ddl = IF(@col_exists = 0,
  'ALTER TABLE `flymoo_ai_generation_task` ADD COLUMN `retry_confirm_reason` varchar(512) NULL DEFAULT '''' COMMENT ''结果未知人工重试确认原因'' AFTER `retry_confirmed_at`',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @idx_exists = (SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_ai_generation_task' AND INDEX_NAME = 'idx_fingerprint');
SET @ddl = IF(@idx_exists = 0,
  'ALTER TABLE `flymoo_ai_generation_task` ADD KEY `idx_fingerprint` (`request_fingerprint`)',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @idx_exists = (SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flymoo_ai_generation_task' AND INDEX_NAME = 'idx_plan');
SET @ddl = IF(@idx_exists = 0,
  'ALTER TABLE `flymoo_ai_generation_task` ADD KEY `idx_plan` (`plan_id`)',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

ALTER TABLE `flymoo_ai_generation_task`
  MODIFY COLUMN `status` tinyint NOT NULL DEFAULT 10 COMMENT '状态：10 PENDING 20 RUNNING 30 SUCCEEDED 40 FAILED 50 CANCELED 60 OUTCOME_UNKNOWN';

CREATE TABLE IF NOT EXISTS `flymoo_ai_generation_call` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
  `task_id` bigint NOT NULL COMMENT '任务 ID',
  `plan_id` bigint NULL DEFAULT NULL COMMENT '生成计划 ID',
  `plan_item_id` bigint NULL DEFAULT NULL COMMENT '计划项 ID',
  `attempt_no` int NOT NULL DEFAULT 1 COMMENT '任务第几次尝试',
  `call_type` varchar(32) NOT NULL DEFAULT '' COMMENT 'IMAGE_GENERATION / VIDEO_SUBMIT / UPSCALE',
  `item_index` int NOT NULL DEFAULT 0 COMMENT '批次内序号（超分逐图）',
  `idempotency_key` varchar(160) NOT NULL DEFAULT '' COMMENT '调用幂等键',
  `request_fingerprint` varchar(64) NOT NULL DEFAULT '' COMMENT '请求指纹',
  `status` varchar(32) NOT NULL DEFAULT 'STARTED' COMMENT 'STARTED/SUCCEEDED/FAILED/OUTCOME_UNKNOWN',
  `external_task_id` varchar(128) NOT NULL DEFAULT '' COMMENT '服务商外部任务 ID',
  `provider_platform` varchar(64) NOT NULL DEFAULT '' COMMENT '服务商平台',
  `provider_model` varchar(128) NOT NULL DEFAULT '' COMMENT '服务商模型',
  `source_url` varchar(1024) NOT NULL DEFAULT '' COMMENT '超分源图 URL',
  `request_snapshot` longtext NULL COMMENT '脱敏请求快照',
  `response_snapshot` longtext NULL COMMENT '脱敏响应快照',
  `output_snapshot` longtext NULL COMMENT '输出快照',
  `result_urls` json NULL COMMENT '结果 URL 列表',
  `error_msg` varchar(1024) NOT NULL DEFAULT '' COMMENT '失败/未知原因',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_tenant_call_idempotency` (`tenant_id`, `idempotency_key`),
  KEY `idx_call_task` (`task_id`, `call_type`, `status`)
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'AI 生成付费调用账本';

CREATE TABLE IF NOT EXISTS `flymoo_ai_generation_plan` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
  `request_id` varchar(64) NOT NULL DEFAULT '' COMMENT '预览幂等键',
  `process_id` bigint NOT NULL COMMENT '上新流程业务主表 ID',
  `node_code` varchar(64) NOT NULL DEFAULT '' COMMENT '节点编码',
  `style_id` bigint NOT NULL DEFAULT 0 COMMENT '默认款式 ID',
  `gen_type` tinyint NOT NULL DEFAULT 1 COMMENT '生成类型',
  `status` varchar(32) NOT NULL DEFAULT 'PENDING_APPROVAL' COMMENT 'PENDING_APPROVAL/APPROVED/CANCELED',
  `approved_by` bigint NULL DEFAULT NULL COMMENT '审批人',
  `approved_at` datetime NULL DEFAULT NULL COMMENT '审批时间',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_tenant_plan_request_id` (`tenant_id`, `request_id`)
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'AI 生成计划';

CREATE TABLE IF NOT EXISTS `flymoo_ai_generation_plan_item` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
  `plan_id` bigint NOT NULL COMMENT '计划 ID',
  `item_index` int NOT NULL DEFAULT 0 COMMENT '计划项序号',
  `label` varchar(128) NOT NULL DEFAULT '' COMMENT '展示名称',
  `style_id` bigint NOT NULL DEFAULT 0 COMMENT '款式 ID',
  `gen_type` tinyint NOT NULL DEFAULT 1 COMMENT '生成类型',
  `model_id` bigint NOT NULL COMMENT '模型 ID',
  `params` json NULL COMMENT '生成参数',
  `ref_material_ids` json NULL COMMENT '参考素材 ID 列表',
  `prompt_id` bigint NOT NULL DEFAULT 0 COMMENT '提示词 ID',
  `prompt` varchar(2048) NULL DEFAULT NULL COMMENT '手填提示词',
  `prompt_snapshot` text NULL COMMENT '提示词快照',
  `request_fingerprint` varchar(64) NOT NULL DEFAULT '' COMMENT '请求指纹',
  `task_id` bigint NULL DEFAULT NULL COMMENT '最近关联任务 ID',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  KEY `idx_plan_item_plan` (`plan_id`, `item_index`)
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'AI 生成计划项';
