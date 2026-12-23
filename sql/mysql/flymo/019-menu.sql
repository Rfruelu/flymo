-- 019 飞牛服装：款式确认权限（幂等）
-- 挂在静物拍摄节点菜单 26053 下；角色授权仍由系统角色管理维护。
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
VALUES (26087, '确认款式', 'flymo:launch-style:confirm', 3, 1, 26053, '', '', '', NULL, 0, b'1', b'1', b'1', 'admin', NOW(), 'admin', NOW(), b'0')
ON DUPLICATE KEY UPDATE `name` = VALUES(`name`), `permission` = VALUES(`permission`), `type` = VALUES(`type`), `sort` = VALUES(`sort`), `parent_id` = VALUES(`parent_id`), `status` = VALUES(`status`), `deleted` = b'0';
