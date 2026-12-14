package com.funk.hrmanagement.module.salary.service;

import com.funk.hrmanagement.module.salary.dto.SalaryBaseDictSaveDTO;
import com.funk.hrmanagement.module.salary.dto.TaskScoreBonusDictSaveDTO;
import com.funk.hrmanagement.module.salary.vo.SalaryBaseDictVO;
import com.funk.hrmanagement.module.salary.vo.TaskScoreBonusDictVO;

import java.util.List;

public interface SalaryDictService {

    List<SalaryBaseDictVO> listBaseDict();

    void saveBaseDict(SalaryBaseDictSaveDTO dto);

    void updateBaseDict(Long id, SalaryBaseDictSaveDTO dto);

    void deleteBaseDict(Long id);

    List<TaskScoreBonusDictVO> listScoreBonusDict();

    void saveScoreBonusDict(TaskScoreBonusDictSaveDTO dto);

    void updateScoreBonusDict(Long id, TaskScoreBonusDictSaveDTO dto);

    void deleteScoreBonusDict(Long id);
}
