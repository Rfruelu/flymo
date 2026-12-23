-- 008 AI 生图端到端：AI 生成任务表（详设 §3.11）
-- 执行前提：无（独立表）

CREATE TABLE IF NOT EXISTS `flymoo_ai_generation_task` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
  `process_id` bigint NOT NULL COMMENT '上新流程业务主表 ID',
  `node_code` varchar(64) NOT NULL DEFAULT '' COMMENT '触发节点编码',
  `style_id` bigint NOT NULL DEFAULT 0 COMMENT '款式 ID；0 = 流程级',
  `gen_type` tinyint NOT NULL DEFAULT 1 COMMENT '生成类型：1 图片 2 视频',
  `model_id` bigint NOT NULL COMMENT '芋道 ai_model 模型 ID',
  `params` json NULL COMMENT '生成参数（尺寸/比例/数量/时长/音频）',
  `ref_material_ids` json NULL COMMENT '参考素材 ID 列表',
  `prompt_id` bigint NOT NULL DEFAULT 0 COMMENT '选用的提示词 ID；0 = 手填',
  `prompt_snapshot` text NULL COMMENT '提示词快照（系统+用户，提交时固化）',
  `request_id` varchar(64) NOT NULL DEFAULT '' COMMENT '创建请求 ID（幂等键）',
  `external_task_id` varchar(128) NOT NULL DEFAULT '' COMMENT '视频服务商外部任务 ID（图片为空）',
  `status` tinyint NOT NULL DEFAULT 10 COMMENT '状态：10 PENDING 20 RUNNING 30 SUCCEEDED 40 FAILED 50 CANCELED',
  `result_material_ids` json NULL COMMENT '结果素材 ID 列表',
  `error_msg` varchar(1024) NOT NULL DEFAULT '' COMMENT '失败原因',
  `retry_count` int NOT NULL DEFAULT 0 COMMENT '提交重试次数',
  `next_poll_time` datetime NULL DEFAULT NULL COMMENT '下次调度时间（视频=下次轮询；图片=恢复扫描依据）',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_tenant_request_id` (`tenant_id`, `request_id`),
  KEY `idx_status_poll` (`status`, `next_poll_time`),
  KEY `idx_process_node` (`process_id`, `node_code`)
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'AI 生成任务表';

-- AI 生成素材归入「AI生成」图片分类（material_type 冗余自分类 type，故 type 必须为 1 图片）
-- 幂等：同 type 下同名只保留一条；代码侧 MaterialServiceImpl#registerAiGenerated 亦有查找兜底
INSERT INTO `flymoo_material_category` (`name`, `type`, `sort`, `status`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `tenant_id`)
SELECT 'AI生成', 1, 90, 0, 'admin', NOW(), 'admin', NOW(), b'0', 1
WHERE NOT EXISTS (SELECT 1 FROM `flymoo_material_category` WHERE `name` = 'AI生成' AND `type` = 1 AND `deleted` = b'0');

-- AI 任务调度 Job（图片恢复扫描；视频轮询见 010）：infra 任务管理页可改 cron / 启停
-- status=2 暂停：需人工开启，避免未配置模型时反复扫描
INSERT INTO `infra_job` (`name`, `status`, `handler_name`, `handler_param`, `cron_expression`, `monitor_timeout`, `retry_count`, `retry_interval`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT 'AI 生成任务调度', 2, 'aiGenerationPollJob', '', '0/5 * * * * ?', 0, 0, 0, 'admin', NOW(), 'admin', NOW(), b'0'
WHERE NOT EXISTS (SELECT 1 FROM `infra_job` WHERE `handler_name` = 'aiGenerationPollJob' AND `deleted` = b'0');