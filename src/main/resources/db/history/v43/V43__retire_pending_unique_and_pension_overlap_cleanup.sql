-- V43: prevent duplicate pending/approved retire records per employee;
--      cleanup overlapping pension grade ranges (keep lowest id).

-- Dedupe open retire records before unique index
DELETE r FROM hr_retire_record r
INNER JOIN hr_retire_record keep
  ON keep.employee_id = r.employee_id
 AND keep.id < r.id
 AND keep.status IN (0, 1)
 AND r.status IN (0, 1);

ALTER TABLE hr_retire_record
  ADD COLUMN pending_employee_id BIGINT
    GENERATED ALWAYS AS (IF(status IN (0, 1), employee_id, NULL)) STORED;

CREATE UNIQUE INDEX uk_retire_pending_employee ON hr_retire_record (pending_employee_id);

-- Remove overlapping grades: if [min,max) intersects another with smaller id, drop larger id
DELETE g FROM hr_pension_grade g
INNER JOIN hr_pension_grade keep
  ON keep.id < g.id
 AND g.min_years < keep.max_years
 AND keep.min_years < g.max_years;