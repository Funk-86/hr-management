package com.funk.hrmanagement.module.workflow.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.funk.hrmanagement.common.exception.BusinessException;
import com.funk.hrmanagement.module.department.entity.Department;
import com.funk.hrmanagement.module.department.mapper.DepartmentMapper;
import com.funk.hrmanagement.module.employee.entity.Employee;
import com.funk.hrmanagement.module.employee.mapper.EmployeeMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** 一次加载组织与有效负责人，供员工列表、审批分派及待办交接共用。 */
@Component
@RequiredArgsConstructor
public class ManagerResolver {
    private final DepartmentMapper departments;
    private final EmployeeMapper employees;

    public Directory directory() {
        return new Directory(departments.selectList(null), departments.activeLeaders());
    }

    public Long resolveFor(Long subjectId, Long applicantId) {
        Employee subject = employees.selectById(subjectId);
        if (subject == null) throw new BusinessException("申请涉及的员工不存在");
        Employee manager = directory().manager(subject, applicantId);
        return manager == null ? null : manager.getId();
    }

    public Set<Long> managedDepartments(Long departmentId, Long employeeId) {
        Directory directory = directory();
        return directory.leads(departmentId, employeeId)
                ? directory.descendants(departmentId) : Set.of(departmentId);
    }

    public boolean eligible(Long employeeId, Long departmentId) {
        return departments.eligibleLeader(employeeId, departmentId) > 0;
    }

    public static final class Directory {
        private final Map<Long, Department> byId;
        private final Map<Long, Employee> leaders;
        private final Map<Long, Set<Long>> children = new HashMap<>();

        public Directory(Collection<Department> departments, Collection<Employee> activeLeaders) {
            byId = departments.stream().collect(Collectors.toMap(Department::getId, d -> d));
            leaders = activeLeaders.stream().collect(Collectors.toMap(Employee::getId, e -> e));
            for (Department dept : departments) {
                children.computeIfAbsent(dept.getParentId(), k -> new HashSet<>()).add(dept.getId());
            }
        }

        public boolean leads(Long deptId, Long employeeId) {
            Department dept = byId.get(deptId);
            Employee leader = leaders.get(employeeId);
            return dept != null && Integer.valueOf(1).equals(dept.getStatus()) && leader != null
                    && Objects.equals(dept.getLeaderId(), employeeId) && Objects.equals(leader.getDeptId(), deptId);
        }

        public Employee manager(Employee employee, Long applicantId) {
            Set<Long> seen = new HashSet<>();
            Long id = employee.getDeptId();
            while (id != null && id != 0) {
                if (!seen.add(id)) throw new BusinessException("部门层级存在循环，请先修正组织架构");
                Department dept = byId.get(id);
                if (dept == null) break;
                Long leader = dept.getLeaderId();
                if (leads(id, leader) && !leader.equals(employee.getId()) && !leader.equals(applicantId)) {
                    return leaders.get(leader);
                }
                id = dept.getParentId();
            }
            return null;
        }

        public Set<Long> descendants(Long root) {
            Set<Long> result = new HashSet<>();
            ArrayDeque<Long> queue = new ArrayDeque<>(List.of(root));
            while (!queue.isEmpty()) {
                Long next = queue.remove();
                if (result.add(next)) queue.addAll(children.getOrDefault(next, Set.of()));
            }
            return result;
        }
    }
}
