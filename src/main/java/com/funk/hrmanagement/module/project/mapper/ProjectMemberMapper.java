package com.funk.hrmanagement.module.project.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import com.funk.hrmanagement.module.project.entity.ProjectMember;

@Mapper
public interface ProjectMemberMapper extends BaseMapper<ProjectMember> {

    @Delete("DELETE FROM hr_project_member WHERE project_id = #{projectId}")
    int physicalDeleteByProjectId(@Param("projectId") Long projectId);

    @Select("SELECT id FROM hr_project_member WHERE project_id = #{projectId} AND employee_id = #{employeeId} LIMIT 1")
    Long findIdIncludingDeleted(@Param("projectId") Long projectId, @Param("employeeId") Long employeeId);

    @Update("UPDATE hr_project_member SET deleted = 0 WHERE id = #{id}")
    int restoreById(@Param("id") Long id);
}