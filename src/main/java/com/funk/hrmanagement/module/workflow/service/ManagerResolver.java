package com.funk.hrmanagement.module.workflow.service;

import lombok.RequiredArgsConstructor;
import com.funk.hrmanagement.module.department.entity.Department;
import com.funk.hrmanagement.module.department.mapper.DepartmentMapper;
import com.funk.hrmanagement.module.employee.entity.Employee;
import com.funk.hrmanagement.module.employee.mapper.EmployeeMapper;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ManagerResolver {

    private final EmployeeMapper employeeMapper;
    private final DepartmentMapper departmentMapper;

    /** 解析直属上级员工ID；无可返回 null（跳过上级节点） */
    public Long resolveManagerEmployeeId(Long applicantEmployeeId) {
        if (applicantEmployeeId == null) {
            return null;
        }
        Employee emp = employeeMapper.selectById(applicantEmployeeId);
        if (emp == null) {
            return null;
        }
        if (emp.getManagerEmployeeId() != null) {
            Employee mgr = employeeMapper.selectById(emp.getManagerEmployeeId());
            if (mgr != null && mgr.getStatus() != null && mgr.getStatus() != 3 && mgr.getStatus() != 4) {
                if (!applicantEmployeeId.equals(mgr.getId())) {
                    return mgr.getId();
                }
            }
        }
        if (emp.getDeptId() == null) {
            return null;
        }
        Department dept = departmentMapper.selectById(emp.getDeptId());
        if (dept == null || dept.getLeaderId() == null) {
            return null;
        }
        if (applicantEmployeeId.equals(dept.getLeaderId())) {
            return null; // 自批跳过
        }
        Employee leader = employeeMapper.selectById(dept.getLeaderId());
        if (leader == null || leader.getStatus() == null || leader.getStatus() == 3 || leader.getStatus() == 4) {
            return null;
        }
        return leader.getId();
    }
}
