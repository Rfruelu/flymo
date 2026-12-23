-- 004 flymoo: data-reference resolve button permission (idempotent), under 002 task-center menu (id=26011)
-- Menu id 26040 (002 used 26010-26011, 005 used 26012-26013, 006 used 26020-26029, 007 used 26030-26039)
-- File kept ASCII-only on purpose so the mysql CLI applies it without charset conversion.

INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
VALUES (26040, 'Node Output Resolve', 'flymoo:launch-node-output:resolve', 3, 3, 26011, '', '', '', NULL, 0, b'1', b'1', b'1', 'admin', NOW(), 'admin', NOW(), b'0')
ON DUPLICATE KEY UPDATE `name` = VALUES(`name`), `permission` = VALUES(`permission`), `parent_id` = VALUES(`parent_id`), `deleted` = b'0';

-- super admin role (id=1) can see it
INSERT INTO `system_role_menu` (`role_id`, `menu_id`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `tenant_id`)
SELECT 1, 26040, 'admin', NOW(), 'admin', NOW(), b'0', 1
WHERE NOT EXISTS (SELECT 1 FROM `system_role_menu` WHERE `role_id` = 1 AND `menu_id` = 26040 AND `deleted` = b'0');