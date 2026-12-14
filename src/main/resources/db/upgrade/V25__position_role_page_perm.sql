-- 页面字典：岗位角色字典菜单
INSERT INTO sys_permission (id, parent_id, perm_name, perm_code, perm_type, path, sort_order, status)
VALUES (73, 7, '岗位角色字典', 'page:/dict/position-role', 1, '/dict/position-role', 4, 1)
ON DUPLICATE KEY UPDATE
    perm_name = VALUES(perm_name),
    perm_code = VALUES(perm_code),
    path = VALUES(path),
    sort_order = VALUES(sort_order),
    status = VALUES(status),
    deleted = 0;

-- 超级管理员默认可见
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT 1, 73 FROM DUAL
WHERE NOT EXISTS (
    SELECT 1 FROM sys_role_permission WHERE role_id = 1 AND permission_id = 73
);
