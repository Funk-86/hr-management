-- 兼容原手工入口。旧版脚本会重绑账号、覆盖密码并删除前四名员工的业务数据，现已停用。
-- 演示数据由 deploy/seed/Initialize-HrDemo.ps1 或 OrganizationDemoTest 在全新的本地 hr_demo 库生成。
-- 使用说明及升级检查见 deploy/seed/README.md。此文件不创建账号，不切换数据库，不改写数据。
SELECT '请使用 deploy/seed/Initialize-HrDemo.ps1 创建独立演示库' AS demo_instructions;
