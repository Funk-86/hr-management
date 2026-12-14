-- V33: candidate should not access workspace; home is recruit-mine
DELETE rp FROM sys_role_permission rp
INNER JOIN sys_role r ON r.id = rp.role_id
INNER JOIN sys_permission p ON p.id = rp.permission_id
WHERE r.role_code = 'CANDIDATE'
  AND p.perm_code IN ('page:/workspace', 'menu.workspace', 'page:/hr/todo');
