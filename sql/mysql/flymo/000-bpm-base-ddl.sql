-- 飞牛服装工作流前置：bpm 模块业务表（MySQL）
-- 说明：基座 ruoyi-vue-pro.sql 仅含 system/infra/yudao 表；Flowable 引擎表（ACT_*）由引擎启动自动创建，
--       但 bpm 业务表（流程定义扩展信息/表单/分类/抄送等）需手动导入。本脚本由 bpm 模块 DO 与测试 DDL 推导，
--       DO 均 extends BaseDO（无 tenant_id）。幂等：CREATE TABLE IF NOT EXISTS。
-- 执行前提：已导入基座 ruoyi-vue-pro.sql；服务已启动一次以生成 ACT_* 引擎表。

CREATE TABLE IF NOT EXISTS `bpm_user_group` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  `name` varchar(63) NOT NULL COMMENT '组名',
  `description` varchar(255) NOT NULL DEFAULT '' COMMENT '描述',
  `status` tinyint NOT NULL COMMENT '状态',
  `user_ids` varchar(255) NOT NULL DEFAULT '' COMMENT '成员编号数组',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`)
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '用户组';

CREATE TABLE IF NOT EXISTS `bpm_category` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  `name` varchar(63) NOT NULL COMMENT '分类名',
  `code` varchar(63) NOT NULL COMMENT '分类编码',
  `description` varchar(255) NOT NULL DEFAULT '' COMMENT '描述',
  `status` tinyint NOT NULL COMMENT '状态',
  `sort` int NOT NULL DEFAULT 0 COMMENT '排序',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`)
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '流程分类';

CREATE TABLE IF NOT EXISTS `bpm_form` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  `name` varchar(63) NOT NULL COMMENT '表单名',
  `status` tinyint NOT NULL COMMENT '状态',
  `fields` text NOT NULL COMMENT '表单项数组',
  `conf` text NOT NULL COMMENT '表单配置',
  `remark` varchar(255) NULL DEFAULT '' COMMENT '备注',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`)
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '动态表单';

CREATE TABLE IF NOT EXISTS `bpm_process_expression` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  `name` varchar(63) NOT NULL COMMENT '表达式名',
  `status` tinyint NOT NULL COMMENT '状态',
  `expression` varchar(255) NOT NULL COMMENT '表达式',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`)
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '流程表达式';

CREATE TABLE IF NOT EXISTS `bpm_process_listener` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  `name` varchar(63) NOT NULL COMMENT '监听器名',
  `status` tinyint NOT NULL COMMENT '状态',
  `type` varchar(30) NOT NULL COMMENT '类型',
  `event` varchar(30) NOT NULL COMMENT '事件',
  `value_type` varchar(30) NOT NULL COMMENT '值类型',
  `value` varchar(255) NOT NULL COMMENT '值',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`)
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '流程监听器';

CREATE TABLE IF NOT EXISTS `bpm_oa_leave` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  `user_id` bigint NOT NULL COMMENT '用户编号',
  `type` tinyint NOT NULL COMMENT '请假类型',
  `reason` varchar(255) NOT NULL COMMENT '请假原因',
  `start_time` datetime NOT NULL COMMENT '开始时间',
  `end_time` datetime NOT NULL COMMENT '结束时间',
  `day` bigint NOT NULL COMMENT '请假天数',
  `status` tinyint NOT NULL COMMENT '审批状态',
  `process_instance_id` varchar(64) NULL DEFAULT '' COMMENT '流程实例编号',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`)
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'OA 请假申请';

CREATE TABLE IF NOT EXISTS `bpm_process_definition_info` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  `process_definition_id` varchar(64) NOT NULL COMMENT '流程定义编号',
  `model_id` varchar(64) NOT NULL COMMENT '流程模型编号',
  `model_type` tinyint NOT NULL COMMENT '模型类型',
  `category` varchar(64) NULL DEFAULT '' COMMENT '分类',
  `icon` varchar(512) NULL DEFAULT '' COMMENT '图标',
  `description` varchar(255) NULL DEFAULT '' COMMENT '描述',
  `form_type` tinyint NULL COMMENT '表单类型',
  `form_id` bigint NULL COMMENT '表单编号',
  `form_conf` text NULL COMMENT '表单配置',
  `form_fields` text NULL COMMENT '表单项数组',
  `form_custom_create_path` varchar(255) NULL DEFAULT '' COMMENT '业务表单创建路径',
  `form_custom_view_path` varchar(255) NULL DEFAULT '' COMMENT '业务表单查看路径',
  `simple_model` mediumtext NULL COMMENT '仿钉钉模型 JSON',
  `visible` bit(1) NOT NULL DEFAULT b'1' COMMENT '是否可见',
  `sort` bigint NULL COMMENT '排序',
  `start_user_ids` varchar(255) NULL DEFAULT '' COMMENT '可发起用户编号数组',
  `start_dept_ids` varchar(255) NULL DEFAULT '' COMMENT '可发起部门编号数组',
  `manager_user_ids` varchar(255) NULL DEFAULT '' COMMENT '可管理用户编号数组',
  `allow_cancel_running_process` bit(1) NULL COMMENT '允许取消运行中流程',
  `allow_withdraw_task` bit(1) NULL COMMENT '允许撤回任务',
  `process_id_rule` varchar(255) NULL DEFAULT '' COMMENT '流程编码规则',
  `auto_approval_type` tinyint NULL COMMENT '自动审批类型',
  `title_setting` varchar(512) NULL DEFAULT '' COMMENT '标题设置',
  `summary_setting` varchar(512) NULL DEFAULT '' COMMENT '摘要设置',
  `process_before_trigger_setting` varchar(512) NULL DEFAULT '' COMMENT '流程前置触发设置',
  `process_after_trigger_setting` varchar(512) NULL DEFAULT '' COMMENT '流程后置触发设置',
  `task_before_trigger_setting` varchar(512) NULL DEFAULT '' COMMENT '任务前置触发设置',
  `task_after_trigger_setting` varchar(512) NULL DEFAULT '' COMMENT '任务后置触发设置',
  `print_template_setting` varchar(512) NULL DEFAULT '' COMMENT '打印模板设置',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  KEY `idx_process_definition_id` (`process_definition_id`)
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '流程定义扩展信息';

CREATE TABLE IF NOT EXISTS `bpm_process_instance_copy` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  `start_user_id` bigint NOT NULL COMMENT '发起人编号',
  `process_instance_name` varchar(255) NULL DEFAULT '' COMMENT '流程实例名',
  `process_instance_id` varchar(64) NOT NULL COMMENT '流程实例编号',
  `process_definition_id` varchar(64) NOT NULL COMMENT '流程定义编号',
  `category` varchar(64) NULL DEFAULT '' COMMENT '分类',
  `activity_id` varchar(64) NULL DEFAULT '' COMMENT '活动编号',
  `activity_name` varchar(64) NULL DEFAULT '' COMMENT '活动名',
  `task_id` varchar(64) NULL DEFAULT '' COMMENT '任务编号',
  `user_id` bigint NOT NULL COMMENT '抄送用户编号',
  `reason` varchar(255) NULL DEFAULT '' COMMENT '抄送理由',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  KEY `idx_user_id` (`user_id`),
  KEY `idx_process_instance_id` (`process_instance_id`)
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '流程实例抄送';