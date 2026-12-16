package com.funk.hrmanagement.module.department.service;

import com.funk.hrmanagement.module.department.dto.DepartmentCreateDTO;
import com.funk.hrmanagement.module.department.dto.DepartmentUpdateDTO;
import com.funk.hrmanagement.module.department.vo.DepartmentTreeVO;

import java.util.List;

public interface DepartmentService {
    record LeaderOption(Long value, String label) {}
    List<LeaderOption> leaderOptions(Long id);
    void createDepartment(DepartmentCreateDTO dto);

    void updateDepartment(Long id,DepartmentUpdateDTO updateDTO);

    void deleteDepartment(Long id);

    //列表树
    List<DepartmentTreeVO> listTree();

    //详情（单个）
    DepartmentTreeVO getById(Long id);

}
