-- 001 飞飞牛：菜单入口（幂等）
-- 执行前提：已导入基座 sql/mysql/ruoyi-vue-pro.sql
-- 菜单 id 从 26001 起，避开基座最大 id（25362）

INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
VALUES (26001, '飞飞牛', '', 2, 50, 0, '/flymoo', 'ep:goods', 'flymoo/index', 'FlymooHealth', 0, b'1', b'1', b'1', 'admin', NOW(), 'admin', NOW(), b'0')
ON DUPLICATE KEY UPDATE `name` = VALUES(`name`), `path` = VALUES(`path`), `component` = VALUES(`component`), `component_name` = VALUES(`component_name`), `deleted` = b'0';

-- 超级管理员角色（id=1）可见
INSERT INTO `system_role_menu` (`role_id`, `menu_id`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `tenant_id`)
SELECT 1, 26001, 'admin', NOW(), 'admin', NOW(), b'0', 1
WHERE NOT EXISTS (SELECT 1 FROM `system_role_menu` WHERE `role_id` = 1 AND `menu_id` = 26001 AND `deleted` = b'0');
