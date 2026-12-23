-- 013 平台上新多实例与视频冻结解锁：平台上新审核表（详设 §3.6）
-- 幂等：CREATE TABLE IF NOT EXISTS，可重复执行
-- 唯一键保证同流程同分支同平台一行，幂等 upsert；支线与主线决定隔离
-- 冻结标志不落库：任务详情实时读流程变量 videoReviewApproved 计算（概设 §6.3）

CREATE TABLE IF NOT EXISTS `flymoo_launch_platform_review` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
  `process_id` bigint NOT NULL COMMENT '上新流程业务主表 ID',
  `branch_type` varchar(32) NOT NULL DEFAULT 'MAIN' COMMENT '分支类型：MAIN 主线 / MANUAL_PAGE_BRANCH 手动支线',
  `platform_code` varchar(32) NOT NULL DEFAULT '' COMMENT '平台编码',
  `assignee_id` bigint NOT NULL DEFAULT 0 COMMENT '平台负责人用户 ID',
  `deadline` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '任务截止时间（launchTarget.deadline）',
  `decision` varchar(32) NOT NULL DEFAULT '' COMMENT '平台决定：空=待办 / APPROVE / RETURN',
  `comment` varchar(1000) NOT NULL DEFAULT '' COMMENT '审核意见',
  `review_time` datetime NULL DEFAULT NULL COMMENT '审核时间',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_process_branch_platform` (`process_id`, `branch_type`, `platform_code`)
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '上新平台审核结果表（主线/支线隔离）';