-- 退休管理不对 HR 共享专员开放（办理归员工关系，发放归薪酬）
DELETE rp
FROM sys_role_permission rp
JOIN sys_role r ON r.id = rp.role_id
JOIN sys_permission p ON p.id = rp.permission_id
WHERE r.role_code = 'HR_SSC'
  AND p.perm_code = 'page:/hr/retire';
