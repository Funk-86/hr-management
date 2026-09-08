-- contract expire page permission
INSERT INTO sys_permission (id, parent_id, perm_name, perm_code, perm_type, path, sort_order, status)
VALUES (74, 2, '合同到期', 'page:/hr/contract-expire', 1, '/hr/contract-expire', 6, 1)
ON DUPLICATE KEY UPDATE
    perm_name = VALUES(perm_name),
    perm_code = VALUES(perm_code),
    path = VALUES(path),
    sort_order = VALUES(sort_order),
    status = VALUES(status),
    deleted = 0;

INSERT INTO sys_role_permission (role_id, permission_id)
SELECT 1, 74 FROM DUAL
WHERE NOT EXISTS (
    SELECT 1 FROM sys_role_permission WHERE role_id = 1 AND permission_id = 74
);

INSERT INTO sys_role_permission (role_id, permission_id)
SELECT 2, 74 FROM DUAL
WHERE NOT EXISTS (
    SELECT 1 FROM sys_role_permission WHERE role_id = 2 AND permission_id = 74
);