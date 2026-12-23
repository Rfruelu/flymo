-- 002 飞飞牛：流程/款式/任务记录（详设 §3.1、§3.2、§3.5）

CREATE TABLE IF NOT EXISTS `flymoo_launch_process` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
  `process_instance_id` varchar(64) NOT NULL DEFAULT '' COMMENT 'Flowable 流程实例 ID',
  `business_key` varchar(64) NOT NULL DEFAULT '' COMMENT '业务单号（唯一）',
  `develop_year` varchar(8) NOT NULL DEFAULT '' COMMENT '开发年份，如 2026',
  `season` varchar(16) NOT NULL DEFAULT '' COMMENT '季节，如 夏/秋',
  `main_platform` varchar(64) NOT NULL DEFAULT '' COMMENT '主推平台',
  `key_style` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否重点款（重点款页面审核多人会签）',
  `status` tinyint NOT NULL DEFAULT 10 COMMENT '业务状态：10 RUNNING 20 COMPLETED 30 TERMINATED',
  `sample_delivery_start_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '样衣交付计划开始时间（定时启动变量来源）',
  `termination_reason` varchar(512) NOT NULL DEFAULT '' COMMENT '终止原因',
  `terminated_by` varchar(64) NOT NULL DEFAULT '' COMMENT '终止人',
  `terminated_at` datetime NULL DEFAULT NULL COMMENT '终止时间',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_tenant_business_key` (`tenant_id`, `business_key`),
  KEY `idx_process_instance_id` (`process_instance_id`),
  KEY `idx_status` (`status`)
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '上新流程业务主表';

CREATE TABLE IF NOT EXISTS `flymoo_launch_style` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
  `process_id` bigint NOT NULL COMMENT '上新流程业务主表 ID',
  `style_no` varchar(64) NOT NULL DEFAULT '' COMMENT '款号',
  `style_name` varchar(128) NOT NULL DEFAULT '' COMMENT '款式名',
  `color` varchar(64) NOT NULL DEFAULT '' COMMENT '颜色',
  `sort` int NOT NULL DEFAULT 0 COMMENT '排序（第几款）',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_process_style_color` (`process_id`, `style_no`, `color`),
  KEY `idx_process_id` (`process_id`)
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '上新款式表（静物拍摄节点确认）';

CREATE TABLE IF NOT EXISTS `flymoo_launch_task_record` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
  `task_id` varchar(64) NOT NULL DEFAULT '' COMMENT 'Flowable 任务 ID',
  `process_id` bigint NOT NULL COMMENT '上新流程业务主表 ID',
  `node_code` varchar(64) NOT NULL DEFAULT '' COMMENT '节点编码',
  `operator_id` bigint NOT NULL DEFAULT 0 COMMENT '操作人用户 ID',
  `decision` varchar(64) NOT NULL DEFAULT '' COMMENT '决定（APPROVE / RETURN_*）',
  `comment` varchar(1000) NOT NULL DEFAULT '' COMMENT '审核意见',
  `attachments` json NULL COMMENT '附件素材 ID 列表',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  KEY `idx_task_id` (`task_id`),
  KEY `idx_process_node` (`process_id`, `node_code`)
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '上新任务操作记录表';
