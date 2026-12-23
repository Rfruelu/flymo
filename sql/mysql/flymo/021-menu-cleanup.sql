-- 021 飞牛服装：清理与本项目无关的前端菜单（幂等）
-- 保留飞牛服装菜单（id >= 26001），以及任务详情动态表单查询依赖的 bpm:form:query 按钮权限（151，侧边栏不展示）。
UPDATE `system_menu`
SET `deleted` = b'1', `update_time` = NOW()
WHERE `deleted` = b'0'
  AND `id` < 26001
  AND `id` <> 151;

UPDATE `system_role_menu`
SET `deleted` = b'1', `update_time` = NOW()
WHERE `deleted` = b'0'
  AND `menu_id` < 26001
  AND `menu_id` <> 151;
