package com.funk.hrmanagement.module.workflow.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Insert;
import com.funk.hrmanagement.module.workflow.entity.WfTask;

@Mapper
public interface WfTaskMapper extends BaseMapper<WfTask> {

    @Select("""
            SELECT * FROM wf_task WHERE biz_type=#{type} AND biz_id=#{id}
            ORDER BY node_seq FOR UPDATE
            """)
    List<WfTask> lockFlow(@Param("type") String type, @Param("id") Long id);

    @Select("""
            SELECT DISTINCT u.id FROM sys_user u
            JOIN sys_user_role ur ON ur.user_id=u.id
            JOIN sys_role r ON r.id=ur.role_id AND r.status=1 AND r.deleted=0
            LEFT JOIN hr_employee e ON e.id=u.employee_id AND e.deleted=0
            WHERE u.status=1 AND u.deleted=0 AND (u.employee_id IS NULL OR e.status IN (1,2))
            AND (#{managerId} IS NULL OR u.employee_id=#{managerId})
            AND ((#{role} IS NULL AND r.role_code IN ('DEPT_MANAGER','HR_ADMIN','HR_SSC','HR_COMP','HR_ER','SUPER_ADMIN'))
              OR r.role_code=#{role})
            AND NOT (u.id <=> #{task.applicantUserId}) AND NOT (u.id <=> #{task.previousUserId})
            AND (u.employee_id IS NULL OR (
                NOT (u.employee_id <=> #{task.previousEmpId}) AND NOT (u.employee_id <=> #{task.applicantEmpId}) AND NOT (u.employee_id <=> #{task.subjectEmpId})
            ))
            """)
    List<Long> recipients(@Param("task") WfTask task, @Param("managerId") Long managerId, @Param("role") String role);

    @Insert("""
            INSERT INTO wf_handover(task_id,old_emp_id,new_emp_id) VALUES(#{id},#{before},#{after})
            """)
    void recordHandover(@Param("id") Long id, @Param("before") Long before, @Param("after") Long after);

    @Select("""
            SELECT CONCAT(DATE_FORMAT(h.changed_at,'%Y-%m-%d %H:%i'), '  ',
                     COALESCE(prev.name,'原负责人'), ' → ', COALESCE(nxt.name,'人事终审'))
            FROM wf_handover h LEFT JOIN hr_employee prev ON prev.id=h.old_emp_id
            LEFT JOIN hr_employee nxt ON nxt.id=h.new_emp_id
            WHERE h.task_id=#{id} ORDER BY h.id
            """)
    List<String> handovers(Long id);

}
