package com.funk.hrmanagement.module.department.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.funk.hrmanagement.module.department.entity.Department;
import com.funk.hrmanagement.module.employee.entity.Employee;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface DepartmentMapper extends BaseMapper<Department> {
    String ELIGIBLE = """
            FROM hr_employee e
            JOIN sys_user u ON u.employee_id=e.id AND u.status=1 AND u.deleted=0
            JOIN sys_user_role ur ON ur.user_id=u.id
            JOIN sys_role r ON r.id=ur.role_id AND r.status=1 AND r.deleted=0
            WHERE e.deleted=0 AND e.status IN (1,2)
              AND r.role_code IN ('DEPT_MANAGER','HR_ADMIN','HR_SSC','HR_COMP','HR_ER','SUPER_ADMIN')
            """;

    @Select("SELECT DISTINCT e.id,e.name,e.dept_id " + ELIGIBLE + """
            AND EXISTS (SELECT 1 FROM sys_department d WHERE d.leader_id=e.id AND d.id=e.dept_id
                        AND d.deleted=0 AND d.status=1)
            """)
    List<Employee> activeLeaders();

    @Select("SELECT DISTINCT e.id, e.name, e.emp_no " + ELIGIBLE + " AND e.dept_id=#{id} ORDER BY e.name,e.id")
    List<Employee> candidates(Long id);

    @Select("SELECT COUNT(*) " + ELIGIBLE + " AND e.id=#{employeeId} AND e.dept_id=#{departmentId}")
    long eligibleLeader(@Param("employeeId") Long employeeId, @Param("departmentId") Long departmentId);

    @Select("SELECT id FROM sys_department WHERE deleted=0 ORDER BY id FOR UPDATE")
    List<Long> lockTree();
}
