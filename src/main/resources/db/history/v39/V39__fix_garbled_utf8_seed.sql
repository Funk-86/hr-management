-- V39 fix garbled utf8 seed data
SET NAMES utf8mb4 COLLATE utf8mb4_unicode_ci;
SET collation_connection = utf8mb4_unicode_ci;

DELETE a FROM hr_job_application a JOIN hr_job_post p ON p.id=a.job_post_id WHERE p.title LIKE '%?%';
DELETE FROM hr_job_post WHERE title LIKE '%?%';

INSERT INTO hr_job_post (title, jd_text, position_id, status, created_by, deleted)
SELECT '高级Java开发工程师', '负责核心业务后端研发与性能优化', (SELECT id FROM sys_position WHERE position_code='DEV' AND deleted=0 LIMIT 1), 'OPEN', 1, 0
WHERE NOT EXISTS (SELECT 1 FROM hr_job_post WHERE title='高级Java开发工程师' AND deleted=0);

INSERT INTO hr_job_post (title, jd_text, position_id, status, created_by, deleted)
SELECT '前端开发工程师', '负责管理端与员工端前端研发', (SELECT id FROM sys_position WHERE position_code='DEV_JR' AND deleted=0 LIMIT 1), 'OPEN', 1, 0
WHERE NOT EXISTS (SELECT 1 FROM hr_job_post WHERE title='前端开发工程师' AND deleted=0);

INSERT INTO hr_job_post (title, jd_text, position_id, status, created_by, deleted)
SELECT '测试开发工程师', '负责自动化测试与质量保障', (SELECT id FROM sys_position WHERE position_code='QA' AND deleted=0 LIMIT 1), 'OPEN', 1, 0
WHERE NOT EXISTS (SELECT 1 FROM hr_job_post WHERE title='测试开发工程师' AND deleted=0);

INSERT INTO hr_job_post (title, jd_text, position_id, status, created_by, deleted)
SELECT '产品经理', '负责人力资源产品规划与需求落地', (SELECT id FROM sys_position WHERE position_code='PM' AND deleted=0 LIMIT 1), 'OPEN', 1, 0
WHERE NOT EXISTS (SELECT 1 FROM hr_job_post WHERE title='产品经理' AND deleted=0);

INSERT INTO hr_job_post (title, jd_text, position_id, status, created_by, deleted)
SELECT '人力资源专员', '负责招聘、入职与员工关系', (SELECT id FROM sys_position WHERE position_code='HR_SPEC' AND deleted=0 LIMIT 1), 'CLOSED', 1, 0
WHERE NOT EXISTS (SELECT 1 FROM hr_job_post WHERE title='人力资源专员' AND deleted=0);


SET @i := 0;
UPDATE hr_leave_request r
JOIN (SELECT id, (@i:=@i+1) AS rn FROM hr_leave_request WHERE reason LIKE '%?%' ORDER BY id) x ON x.id=r.id
SET r.reason = CONCAT(ELT(((x.rn-1)%12)+1, '家中有事需请假处理','身体不适就诊休息','陪同家人就医','办理个人证件事务','孩子学校家长会','牙科复诊','回老家处理房产手续','结婚登记手续办理','搬家整理一天','体检预约','突发肠胃炎','鼻炎发作需休息'), '（', x.rn, '）');

SET @i := 0;
UPDATE hr_overtime_request o
JOIN (SELECT id, (@i:=@i+1) AS rn FROM hr_overtime_request WHERE reason LIKE '%?%' ORDER BY id) x ON x.id=o.id
SET o.reason = CONCAT(ELT(((x.rn-1)%8)+1, '版本上线保障值班','月底结账加班','客户紧急需求联调','招聘高峰期面试排期','发布窗口变更验证','数据核对与对账','活动页面紧急修复','绩效材料汇总'), '（', x.rn, '）');

SET @i := 0;
UPDATE hr_attendance_appeal a
JOIN (SELECT id, (@i:=@i+1) AS rn FROM hr_attendance_appeal WHERE reason LIKE '%?%' ORDER BY id) x ON x.id=a.id
SET a.reason = CONCAT(ELT(((x.rn-1)%4)+1, '忘记打卡，当天正常出勤','外勤归来漏打下班卡','系统故障导致未记录','手机没电未能打卡'), '（', x.rn, '）');

SET @i := 0;
UPDATE hr_field_work_request f
JOIN (SELECT id, (@i:=@i+1) AS rn FROM hr_field_work_request WHERE reason LIKE '%?%' ORDER BY id) x ON x.id=f.id
SET f.reason = CONCAT(ELT(((x.rn-1)%5)+1, '客户现场调研','驻场实施支持','供应商洽谈','展会布展支持','分公司巡检'), '（', x.rn, '）'),
    f.location = ELT(((x.rn-1)%5)+1, '陆家嘴客户现场','张江园区','徐汇滨江办公室','苏州分公司','杭州合作方');

SET @i := 0;
UPDATE hr_personnel_change c
JOIN (SELECT id, (@i:=@i+1) AS rn FROM hr_personnel_change WHERE reason LIKE '%?%' AND deleted=0 ORDER BY id) x ON x.id=c.id
SET c.reason = CONCAT(ELT(((x.rn-1)%5)+1, '组织架构调整调岗','年度调薪','个人发展申请转岗','项目需要部门借调','绩效晋升调薪'), '（', x.rn, '）');

SET @i := 0;
UPDATE hr_performance_review p
JOIN (SELECT id, (@i:=@i+1) AS rn FROM hr_performance_review WHERE comment_text LIKE '%?%' AND deleted=0 ORDER BY id) x ON x.id=p.id
SET p.comment_text = ELT(((x.rn-1)%5)+1, '本月目标完成情况良好，协作积极。','关键交付稳定，需加强主动汇报。','攻坚任务表现突出，建议下一周期承担更多带教。','质量意识强，进度偶有滞后。','客户反馈正面，持续保持。');

SET @i := 0;
UPDATE hr_project p
JOIN (SELECT id, (@i:=@i+1) AS rn FROM hr_project WHERE name LIKE '%?%' AND deleted=0 ORDER BY id) x ON x.id=p.id
SET p.name = ELT(((x.rn-1)%30)+1, '智能考勤二期建设','薪酬核算引擎升级','招聘漏斗可视化','员工自助门户改版','绩效目标对齐平台','合同到期预警改造','组织主数据治理','假期额度自动核算','加班转调休闭环','入离职电子签流程','考勤异常智能申诉','工龄津贴规则引擎','面试官排班系统','候选人体验优化','项目工时采集','任务大厅协作增强','社保公积金对接','个税专项附加同步','部门看板BI','移动端打卡稳定性','人脸识别门禁联调','权限矩阵梳理','审计日志合规增强','数据脱敏专项','跨部门协作OKR','新人导师制落地','年终奖测算工具','编制与预算联动','外勤轨迹合规','假期日历统一'),
    p.description = CONCAT(ELT(((x.rn-1)%30)+1, '智能考勤二期建设','薪酬核算引擎升级','招聘漏斗可视化','员工自助门户改版','绩效目标对齐平台','合同到期预警改造','组织主数据治理','假期额度自动核算','加班转调休闭环','入离职电子签流程','考勤异常智能申诉','工龄津贴规则引擎','面试官排班系统','候选人体验优化','项目工时采集','任务大厅协作增强','社保公积金对接','个税专项附加同步','部门看板BI','移动端打卡稳定性','人脸识别门禁联调','权限矩阵梳理','审计日志合规增强','数据脱敏专项','跨部门协作OKR','新人导师制落地','年终奖测算工具','编制与预算联动','外勤轨迹合规','假期日历统一'), '：覆盖需求、开发、联调与上线验收。');

SET @i := 0;
UPDATE hr_task t
JOIN (SELECT id, (@i:=@i+1) AS rn FROM hr_task WHERE title LIKE '%?%' AND deleted=0 ORDER BY id) x ON x.id=t.id
SET t.title = CONCAT(ELT(((x.rn-1)%16)+1, '梳理接口字段映射','补齐单元测试覆盖','联调第三方回调','修复列表分页边界','优化导出性能','完善权限校验','编写操作手册','整理上线检查单','复核薪资样例','核对假期余额','配置审批节点','回填历史单据','压测分页接口','排查慢查询','补充埋点事件','更新接口文档'), '-', LPAD(x.rn,3,'0')),
    t.content = CONCAT('按里程碑推进：', ELT(((x.rn-1)%16)+1, '梳理接口字段映射','补齐单元测试覆盖','联调第三方回调','修复列表分页边界','优化导出性能','完善权限校验','编写操作手册','整理上线检查单','复核薪资样例','核对假期余额','配置审批节点','回填历史单据','压测分页接口','排查慢查询','补充埋点事件','更新接口文档'));

SET @i := 0;
UPDATE sys_notification n
JOIN (SELECT id, (@i:=@i+1) AS rn FROM sys_notification WHERE title LIKE '%?%' AND deleted=0 ORDER BY id) x ON x.id=n.id
SET n.title = ELT(((x.rn-1)%4)+1, '你有新的任务待接收','绩效评价已开放填写','本月考勤异常提醒','合同将于30天内到期'),
    n.content = '请及时在系统中查看并处理。';

UPDATE hr_employee_document d
JOIN hr_employee e ON e.id=d.employee_id
SET d.title = CONCAT(e.name, '劳动合同')
WHERE d.title LIKE '%?%' AND d.deleted=0;

UPDATE hr_contract_renew SET remark='到期续签' WHERE remark LIKE '%?%';

UPDATE hr_retire_record SET reason='到达法定退休年龄申请办理退休'
WHERE reason LIKE '%?%';

INSERT INTO hr_job_application (job_post_id, candidate_user_id, resume_text, status, deleted)
SELECT jp.id, u.id,
       CONCAT('求职意向：', jp.title, '。具备相关岗位经验，可尽快到岗。'),
       ELT(MOD(u.id,5)+1, 'APPLIED','SCORED','PASSED','REJECTED','APPLIED'), 0
FROM sys_user u
JOIN hr_job_post jp ON jp.title IN ('高级Java开发工程师','前端开发工程师','测试开发工程师','产品经理','人力资源专员') AND jp.deleted=0 AND jp.status='OPEN'
WHERE u.username LIKE 'cand%' AND u.deleted=0 AND u.employee_id IS NULL
  AND MOD(u.id+jp.id,3)=0
  AND NOT EXISTS (SELECT 1 FROM hr_job_application a WHERE a.job_post_id=jp.id AND a.candidate_user_id=u.id AND a.deleted=0);

SELECT
 (SELECT COUNT(*) FROM hr_job_post WHERE title LIKE '%?%' AND deleted=0) bad_jobs,
 (SELECT COUNT(*) FROM hr_leave_request WHERE reason LIKE '%?%') bad_leave,
 (SELECT COUNT(*) FROM hr_project WHERE name LIKE '%?%' AND deleted=0) bad_project,
 (SELECT COUNT(*) FROM hr_task WHERE title LIKE '%?%' AND deleted=0) bad_task,
 (SELECT title FROM hr_job_post WHERE title NOT LIKE '%?%' AND deleted=0 ORDER BY id DESC LIMIT 1) sample_job,
 (SELECT HEX(title) FROM hr_job_post WHERE title NOT LIKE '%?%' AND deleted=0 ORDER BY id DESC LIMIT 1) sample_hex;
