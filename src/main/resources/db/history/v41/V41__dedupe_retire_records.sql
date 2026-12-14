-- V41: 清理重复退休单（同员工保留最早一条待审/待生效）
DELETE t FROM wf_task t
INNER JOIN hr_retire_record r ON t.biz_type = 'RETIRE' AND t.biz_id = r.id
INNER JOIN hr_retire_record keep ON keep.employee_id = r.employee_id
  AND keep.id < r.id
  AND keep.status IN (0, 1)
  AND r.status IN (0, 1);

DELETE r FROM hr_retire_record r
INNER JOIN hr_retire_record keep ON keep.employee_id = r.employee_id
  AND keep.id < r.id
  AND keep.status IN (0, 1)
  AND r.status IN (0, 1);
