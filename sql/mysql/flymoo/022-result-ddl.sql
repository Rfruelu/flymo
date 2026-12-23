-- 031 生成结果管理与节点回写契约：候选结果表（原始/生成/精修 + 选用状态/操作人/时间）
-- 执行前提：008-ddl.sql、020-p0-ddl.sql 已执行
-- 幂等：CREATE TABLE IF NOT EXISTS，可重复执行

CREATE TABLE IF NOT EXISTS `flymoo_ai_generation_candidate` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
  `task_id` bigint NOT NULL COMMENT 'AI 生成任务 ID',
  `process_id` bigint NOT NULL COMMENT '上新流程业务主表 ID',
  `node_code` varchar(64) NOT NULL DEFAULT '' COMMENT '触发节点编码',
  `style_id` bigint NOT NULL DEFAULT 0 COMMENT '款式 ID；0=流程级',
  `gen_type` tinyint NOT NULL DEFAULT 1 COMMENT '生成类型：1 图片 / 2 视频',
  `plan_id` bigint NULL DEFAULT NULL COMMENT '所属生成计划 ID',
  `plan_item_id` bigint NULL DEFAULT NULL COMMENT '所属生成计划项 ID',
  `source_type` tinyint NOT NULL DEFAULT 2 COMMENT '来源类型：1 原始 / 2 生成 / 3 精修',
  `material_id` bigint NOT NULL COMMENT '候选素材 ID（flymoo_material.id）',
  `file_url` varchar(512) NOT NULL DEFAULT '' COMMENT '候选文件 URL',
  `name` varchar(128) NOT NULL DEFAULT '' COMMENT '候选名称',
  `resolution` varchar(32) NOT NULL DEFAULT '' COMMENT '分辨率（视频恒为空串）',
  `parent_candidate_id` bigint NULL DEFAULT NULL COMMENT '精修来源候选 ID（指向被精修替换的生成候选）',
  `select_status` tinyint NOT NULL DEFAULT 0 COMMENT '选用状态：0 候选 / 1 已选用 / 2 已弃用',
  `selected_by` bigint NULL DEFAULT NULL COMMENT '选用操作人',
  `selected_at` datetime NULL DEFAULT NULL COMMENT '选用时间',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_task_source_material` (`task_id`, `source_type`, `material_id`),
  KEY `idx_task_status` (`task_id`, `select_status`),
  KEY `idx_process_node_status` (`process_id`, `node_code`, `select_status`)
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'AI 生成候选结果表（031 结果选管与来源链）';
