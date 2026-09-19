package org.example.hrmanagement.module.salary.service;

import org.example.hrmanagement.module.salary.dto.SeniorityGradeSaveDTO;
import org.example.hrmanagement.module.salary.entity.SeniorityGrade;
import org.example.hrmanagement.module.salary.vo.SeniorityGradeVO;

import java.util.List;

public interface SeniorityGradeService {
    List<SeniorityGradeVO> list();
    Long create(SeniorityGradeSaveDTO dto);
    void update(Long id, SeniorityGradeSaveDTO dto);
    void delete(Long id);
    SeniorityGrade matchEnabled(int effectiveYears);
}
