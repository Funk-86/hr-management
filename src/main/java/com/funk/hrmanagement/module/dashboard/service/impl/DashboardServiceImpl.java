package com.funk.hrmanagement.module.dashboard.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.funk.hrmanagement.common.exception.BusinessException;
import com.funk.hrmanagement.common.util.SecurityUtil;
import com.funk.hrmanagement.module.attendance.entity.Attendance;
import com.funk.hrmanagement.module.attendance.mapper.AttendanceMapper;
import com.funk.hrmanagement.module.dashboard.dto.DashboardDTO;
import com.funk.hrmanagement.module.dashboard.service.DashboardService;
import com.funk.hrmanagement.module.dashboard.vo.DashboardVO;
import com.funk.hrmanagement.module.dashboard.vo.HrStatsVO;
import com.funk.hrmanagement.module.department.entity.Department;
import com.funk.hrmanagement.module.department.mapper.DepartmentMapper;
import com.funk.hrmanagement.module.employee.entity.Employee;
import com.funk.hrmanagement.module.employee.mapper.EmployeeMapper;
import com.funk.hrmanagement.module.project.entity.Project;
import com.funk.hrmanagement.module.project.mapper.ProjectMapper;
import com.funk.hrmanagement.module.project.service.ProjectService;
import com.funk.hrmanagement.module.salary.entity.Salary;
import com.funk.hrmanagement.module.salary.mapper.SalaryMapper;
import com.funk.hrmanagement.module.task.entity.Task;
import com.funk.hrmanagement.module.task.mapper.TaskMapper;
import com.funk.hrmanagement.module.workflow.constant.WfTaskStatus;
import com.funk.hrmanagement.module.workflow.entity.WfTask;
import com.funk.hrmanagement.module.workflow.mapper.WfTaskMapper;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class DashboardServiceImpl implements DashboardService {

    private static final DateTimeFormatter YEAR_MONTH = DateTimeFormatter.ofPattern("yyyy-MM");

    private final AttendanceMapper attendanceMapper;
    private final EmployeeMapper employeeMapper;
    private final DepartmentMapper departmentMapper;
    private final ProjectService projectService;
    private final ProjectMapper projectMapper;
    private final TaskMapper taskMapper;
    private final SalaryMapper salaryMapper;
    private final WfTaskMapper wfTaskMapper;

    @Override
    public DashboardVO getDashboard(DashboardDTO dto) {
        String yearMonthText = StringUtils.hasText(dto.getYearMonth())
                ? dto.getYearMonth()
                : YearMonth.now().format(YEAR_MONTH);
        YearMonth ym;
        try {
            ym = YearMonth.parse(yearMonthText, YEAR_MONTH);
        } catch (Exception e) {
            throw new BusinessException("年月参数格式应为 yyyy-MM，如 2026-06");
        }

        int year = ym.getYear();
        int month = ym.getMonthValue();
        int totalDays = ym.lengthOfMonth();

        // 汇总指标
        long totalEmployees = employeeMapper.selectCount(
                new LambdaQueryWrapper<Employee>().in(Employee::getStatus, 1, 2));

        LocalDate monthStart = ym.atDay(1);
        LocalDate monthEnd = ym.atEndOfMonth();
        long newHiresThisMonth = employeeMapper.selectCount(
                new LambdaQueryWrapper<Employee>()
                        .ge(Employee::getHireDate, monthStart)
                        .le(Employee::getHireDate, monthEnd));

        long pendingApprovals = countMyPendingWorkflow();

        DashboardVO vo = new DashboardVO();
        vo.setYear(year);
        vo.setMonth(month);
        vo.setTotalDays(totalDays);
        vo.setTotalEmployees(totalEmployees);
        vo.setNewHiresThisMonth(newHiresThisMonth);
        vo.setPendingApprovals(pendingApprovals);
        vo.setDepartmentDistribution(buildDepartmentDistribution());
        vo.setProjectCount(projectService.countMyActiveProjects());

        // 个人考勤日历
        if (SecurityUtil.hasRole("SUPER_ADMIN") && !SecurityUtil.hasAnyRole(
                "HR_ADMIN", "HR_SSC", "HR_COMP", "HR_ER", "DEPT_MANAGER", "EMPLOYEE")) {
            vo.setTeamCount(0L);
            vo.setDayStatus(new ArrayList<>(Collections.nCopies(totalDays, 0)));
            vo.setPunchDays(0);
            vo.setNormalCount(0);
            vo.setLateCount(0);
            return vo;
        }

        Long employeeId = SecurityUtil.requireEmployeeId();
        Employee me = employeeMapper.selectById(employeeId);
        long teamCount = 0L;
        if (me != null && me.getDeptId() != null) {
            teamCount = employeeMapper.selectCount(
                    new LambdaQueryWrapper<Employee>()
                            .eq(Employee::getDeptId, me.getDeptId())
                            .in(Employee::getStatus, 1, 2));
        }
        vo.setTeamCount(teamCount);

        LocalDate start = ym.atDay(1);
        LocalDate endExclusive = ym.plusMonths(1).atDay(1);

        List<Attendance> records = attendanceMapper.selectList(
                new LambdaQueryWrapper<Attendance>()
                        .eq(Attendance::getEmployeeId, employeeId)
                        .ge(Attendance::getAttendDate, start)
                        .lt(Attendance::getAttendDate, endExclusive)
                        .orderByAsc(Attendance::getAttendDate));

        List<Integer> dayStatus = new ArrayList<>(Collections.nCopies(totalDays, 0));
        for (Attendance record : records) {
            int dayIndex = record.getAttendDate().getDayOfMonth() - 1;
            dayStatus.set(dayIndex, record.getStatus());
        }

        int punchDays = 0, normalCount = 0, lateCount = 0;
        for (Integer status : dayStatus) {
            if (status != null && status > 0) punchDays++;
            if (Integer.valueOf(1).equals(status)) normalCount++;
            if (Integer.valueOf(2).equals(status)) lateCount++;
        }

        vo.setDayStatus(dayStatus);
        vo.setPunchDays(punchDays);
        vo.setNormalCount(normalCount);
        vo.setLateCount(lateCount);
        return vo;
    }

    @Override
    public HrStatsVO getHrStats(String yearMonth) {
        if (!SecurityUtil.isHrStaff()) {
            throw new BusinessException("仅人事管理员可查看统计看板");
        }
        String ymText = StringUtils.hasText(yearMonth)
                ? yearMonth
                : YearMonth.now().format(YEAR_MONTH);
        YearMonth ym;
        try {
            ym = YearMonth.parse(ymText, YEAR_MONTH);
        } catch (Exception e) {
            throw new BusinessException("年月参数格式应为 yyyy-MM");
        }

        HrStatsVO vo = new HrStatsVO();
        vo.setYearMonth(ym.format(YEAR_MONTH));

        Long totalEmployees = employeeMapper.selectCount(
                new LambdaQueryWrapper<Employee>().in(Employee::getStatus, 1, 2));
        vo.setTotalEmployees(totalEmployees == null ? 0L : totalEmployees);

        vo.setDepartmentDistribution(buildDepartmentDistribution());

        LocalDate start = ym.atDay(1);
        LocalDate endExclusive = ym.plusMonths(1).atDay(1);
        List<Attendance> attendances = attendanceMapper.selectList(
                new LambdaQueryWrapper<Attendance>()
                        .ge(Attendance::getAttendDate, start)
                        .lt(Attendance::getAttendDate, endExclusive)
                        .in(Attendance::getStatus, 2, 3, 4));
        long late = attendances.stream().filter(a -> Objects.equals(a.getStatus(), 2)).count();
        long early = attendances.stream().filter(a -> Objects.equals(a.getStatus(), 3)).count();
        long absent = attendances.stream().filter(a -> Objects.equals(a.getStatus(), 4)).count();
        Map<String, Long> abnormal = new LinkedHashMap<>();
        abnormal.put("迟到", late);
        abnormal.put("早退", early);
        abnormal.put("缺勤", absent);
        vo.setAttendanceAbnormal(abnormal);
        vo.setAttendanceAbnormalCount(late + early + absent);

        List<Salary> salaries = salaryMapper.selectList(
                new LambdaQueryWrapper<Salary>().eq(Salary::getSalaryMonth, vo.getYearMonth()));
        BigDecimal totalAmount = salaries.stream()
                .map(Salary::getActualSalary)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        long paid = salaries.stream().filter(s -> Objects.equals(s.getStatus(), 1)).count();
        long pending = salaries.stream().filter(s -> Objects.equals(s.getStatus(), 0)).count();
        vo.setSalaryTotalAmount(totalAmount);
        vo.setSalaryPaidCount(paid);
        vo.setSalaryPendingCount(pending);

        Long taskTotal = taskMapper.selectCount(
                new LambdaQueryWrapper<Task>()
                        .eq(Task::getParentId, 0)
                        .ne(Task::getStatus, 3));
        Long taskDone = taskMapper.selectCount(
                new LambdaQueryWrapper<Task>()
                        .eq(Task::getParentId, 0)
                        .eq(Task::getStatus, 2));
        long tt = taskTotal == null ? 0L : taskTotal;
        long td = taskDone == null ? 0L : taskDone;
        vo.setTaskTotalCount(tt);
        vo.setTaskDoneCount(td);
        vo.setTaskCompletionRate(tt == 0 ? 0 : (int) Math.round(td * 100.0 / tt));

        Long projectTotal = projectMapper.selectCount(
                new LambdaQueryWrapper<Project>().ne(Project::getStatus, 3));
        Long projectDone = projectMapper.selectCount(
                new LambdaQueryWrapper<Project>().eq(Project::getStatus, 2));
        long pt = projectTotal == null ? 0L : projectTotal;
        long pd = projectDone == null ? 0L : projectDone;
        vo.setProjectTotalCount(pt);
        vo.setProjectDoneCount(pd);
        vo.setProjectCompletionRate(pt == 0 ? 0 : (int) Math.round(pd * 100.0 / pt));

        return vo;
    }

    /**
     * 人力分布：按挂在根部门下的一级部门统计（含该部门全部下级的在职/试用员工）。
     * 直接挂在根上的员工计入根部门名称。
     */
    private Map<String, Long> buildDepartmentDistribution() {
        List<Department> depts = departmentMapper.selectList(null);
        if (depts == null || depts.isEmpty()) {
            return Map.of();
        }

        Set<Long> rootIds = depts.stream()
                .filter(d -> d.getParentId() == null || d.getParentId() == 0L)
                .map(Department::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        Map<Long, List<Long>> childrenMap = new HashMap<>();
        for (Department d : depts) {
            if (d.getId() == null) {
                continue;
            }
            Long pid = d.getParentId() == null ? 0L : d.getParentId();
            childrenMap.computeIfAbsent(pid, k -> new ArrayList<>()).add(d.getId());
        }

        List<Employee> activeEmployees = employeeMapper.selectList(
                new LambdaQueryWrapper<Employee>().in(Employee::getStatus, 1, 2));
        Map<Long, Long> empCountByDept = new HashMap<>();
        for (Employee e : activeEmployees) {
            if (e.getDeptId() == null) {
                continue;
            }
            empCountByDept.merge(e.getDeptId(), 1L, Long::sum);
        }

        Map<String, Long> result = new LinkedHashMap<>();
        // 一级业务部门：父级是根
        List<Department> firstLevel = depts.stream()
                .filter(d -> d.getParentId() != null && rootIds.contains(d.getParentId()))
                .sorted(Comparator.comparing(Department::getSortOrder, Comparator.nullsLast(Integer::compareTo))
                        .thenComparing(Department::getId))
                .toList();

        for (Department dept : firstLevel) {
            Set<Long> scope = new HashSet<>();
            collectDescendantIds(dept.getId(), childrenMap, scope);
            long count = scope.stream().mapToLong(id -> empCountByDept.getOrDefault(id, 0L)).sum();
            result.put(dept.getDeptName(), count);
        }

        // 根节点直属员工（未挂到子部门）
        for (Department root : depts) {
            if (root.getId() == null || !rootIds.contains(root.getId())) {
                continue;
            }
            long direct = empCountByDept.getOrDefault(root.getId(), 0L);
            if (direct > 0) {
                result.put(root.getDeptName() + "（直属）", direct);
            }
        }

        // 无部门归属
        long unassigned = activeEmployees.stream().filter(e -> e.getDeptId() == null).count();
        if (unassigned > 0) {
            result.put("未分配部门", unassigned);
        }

        return result;
    }

    /** 当前用户可处理的统一待办数（含请假/加班/异动等） */
    private long countMyPendingWorkflow() {
        LambdaQueryWrapper<WfTask> qw = new LambdaQueryWrapper<WfTask>()
                .eq(WfTask::getStatus, WfTaskStatus.PENDING);
        if (!SecurityUtil.isSuperAdmin()) {
            Long empId = SecurityUtil.getEmployeeId();
            List<String> roles = SecurityUtil.getRoles();
            qw.and(w -> {
                boolean any = false;
                if (empId != null) {
                    w.eq(WfTask::getAssigneeEmpId, empId);
                    any = true;
                }
                if (roles != null && !roles.isEmpty()) {
                    if (any) {
                        w.or().in(WfTask::getAssigneeRole, roles);
                    } else {
                        w.in(WfTask::getAssigneeRole, roles);
                    }
                } else if (!any) {
                    w.eq(WfTask::getId, -1L);
                }
            });
            // 仅展示当前可操作节点：一级待办，或一级已结束后的二级
            qw.and(w -> w.eq(WfTask::getNodeSeq, 1)
                    .or(x -> x.eq(WfTask::getNodeSeq, 2)
                            .apply("NOT EXISTS (SELECT 1 FROM wf_task t2 WHERE t2.biz_type=wf_task.biz_type AND t2.biz_id=wf_task.biz_id AND t2.node_seq=1 AND t2.status=0)")));
        }
        Long count = wfTaskMapper.selectCount(qw);
        return count == null ? 0L : count;
    }

    private void collectDescendantIds(Long deptId, Map<Long, List<Long>> childrenMap, Set<Long> out) {
        if (deptId == null || !out.add(deptId)) {
            return;
        }
        List<Long> children = childrenMap.getOrDefault(deptId, List.of());
        for (Long childId : children) {
            collectDescendantIds(childId, childrenMap, out);
        }
    }
}
