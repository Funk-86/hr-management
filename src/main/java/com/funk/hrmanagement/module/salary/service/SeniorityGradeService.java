package com.funk.hrmanagement.module.salary.service;

import com.funk.hrmanagement.module.salary.dto.SeniorityGradeSaveDTO;
import com.funk.hrmanagement.module.salary.entity.SeniorityGrade;
import com.funk.hrmanagement.module.salary.vo.SeniorityGradeVO;

import java.util.List;

public interface SeniorityGradeService {
    List<SeniorityGradeVO> list();
    Long create(SeniorityGradeSaveDTO dto);
    void update(Long id, SeniorityGradeSaveDTO dto);
    void delete(Long id);
    SeniorityGrade matchEnabled(int effectiveYears);
}
