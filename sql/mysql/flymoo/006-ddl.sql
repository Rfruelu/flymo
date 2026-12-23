-- 006 素材库：素材分类表（§3.7）+ 素材表（§3.8）
-- 幂等：CREATE TABLE IF NOT EXISTS；tenant_id 必备（tenant 拦截器 ignore-tables 为空）

CREATE TABLE IF NOT EXISTS `flymoo_material_category` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
  `name` varchar(64) NOT NULL DEFAULT '' COMMENT '分类名称（模特/场景/道具/服装等）',
  `type` tinyint NOT NULL DEFAULT 1 COMMENT '素材类型：1 图片 2 视频',
  `sort` int NOT NULL DEFAULT 0 COMMENT '排序',
  `status` tinyint NOT NULL DEFAULT 0 COMMENT '状态：0 启用 1 停用（芋道 CommonStatusEnum）',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  KEY `idx_type_status` (`type`, `status`)
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '素材分类表';

CREATE TABLE IF NOT EXISTS `flymoo_material` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
  `category_id` bigint NOT NULL COMMENT '素材分类 ID',
  `material_type` tinyint NOT NULL DEFAULT 1 COMMENT '素材类型：1 图片 2 视频（冗余分类类型，免 join 过滤）',
  `name` varchar(128) NOT NULL DEFAULT '' COMMENT '素材名称',
  `file_url` varchar(512) NOT NULL DEFAULT '' COMMENT '文件 URL（infra 文件服务）',
  `resolution` varchar(32) NOT NULL DEFAULT '' COMMENT '分辨率，如 2048x2048',
  `source` tinyint NOT NULL DEFAULT 1 COMMENT '来源：1 上传 2 AI生成 3 道具同步',
  `style_no` varchar(64) NOT NULL DEFAULT '' COMMENT '款号（服装类素材）',
  `color` varchar(64) NOT NULL DEFAULT '' COMMENT '颜色（服装类素材）',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  KEY `idx_category_id` (`category_id`),
  KEY `idx_style_color` (`style_no`, `color`)
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '素材表';