-- V42: dedupe overlapping pension grades (keep lowest id per min_years); grant page:/hr/contract to HR_ER
-- Note: optional UNIQUE(min_years) later; retire record dedupe already done in V41

DELETE g FROM hr_pension_grade g
INNER JOIN hr_pension_grade keep ON keep.min_years = g.min_years AND keep.id < g.id;

INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM sys_role r
JOIN sys_permission p ON p.perm_code = 'page:/hr/contract'
WHERE r.role_code = 'HR_ER';