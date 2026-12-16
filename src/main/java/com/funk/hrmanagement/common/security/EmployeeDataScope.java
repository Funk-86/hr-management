package com.funk.hrmanagement.common.security;

import lombok.RequiredArgsConstructor;
import com.funk.hrmanagement.common.exception.BusinessException;
import com.funk.hrmanagement.common.util.SecurityUtil;
import com.funk.hrmanagement.module.employee.entity.Employee;
import com.funk.hrmanagement.module.employee.mapper.EmployeeMapper;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.Set;
import com.funk.hrmanagement.module.workflow.service.ManagerResolver;

/**
 * 员工数据范围校验：与列表查询 {@code buildListWrapper} 规则一致。
 */
@Component
@RequiredArgsConstructor
public class EmployeeDataScope {

    private final EmployeeMapper employeeMapper;
    private final ManagerResolver managers;

    public Set<Long> managedDepartments() {
        return managers.managedDepartments(SecurityUtil.requireDeptId(), SecurityUtil.requireEmployeeId());
    }

    public boolean covers(Long departmentId) {
        Long own = SecurityUtil.requireDeptId();
        return Objects.equals(own, departmentId) || (departmentId != null
                && SecurityUtil.hasRole("DEPT_MANAGER") && managedDepartments().contains(departmentId));
    }

    /** 查看员工详情/关联数据 */
    public void assertCanView(Long employeeId) {
        if (employeeId == null) {
            throw new BusinessException("员工ID不能为空");
        }
        if (SecurityUtil.isHrStaff()) {
            return;
        }
        if (SecurityUtil.hasRole("EMPLOYEE") && !SecurityUtil.isManagerUp()) {
            if (!Objects.equals(employeeId, SecurityUtil.requireEmployeeId())) {
                throw new BusinessException("无权查看该员工信息");
            }
            return;
        }
        Employee emp = employeeMapper.selectById(employeeId);
        if (emp == null || !covers(emp.getDeptId())) {
            throw new BusinessException("无权查看该员工信息");
        }
    }

    /** 修改/删除员工（经理及以上或 HR） */
    public void assertCanManage(Long employeeId) {
        assertCanView(employeeId);
        if (SecurityUtil.isHrStaff()) {
            return;
        }
        if (SecurityUtil.hasRole("EMPLOYEE") && !SecurityUtil.isManagerUp()) {
            throw new BusinessException("无权操作员工信息");
        }
    }
}
