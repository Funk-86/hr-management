package com.funk.hrmanagement.module.salary.service;

import com.funk.hrmanagement.common.dto.PageQuery;
import com.funk.hrmanagement.common.result.PageResult;
import com.funk.hrmanagement.module.salary.dto.AttendanceDeductRuleUpdateDTO;
import com.funk.hrmanagement.module.salary.dto.SalaryBatchGenerateDTO;
import com.funk.hrmanagement.module.salary.dto.SalaryCreateDTO;
import com.funk.hrmanagement.module.salary.dto.SalaryGenerateDTO;
import com.funk.hrmanagement.module.salary.dto.SalaryUpdateDTO;
import com.funk.hrmanagement.module.salary.vo.AttendanceDeductRuleVO;
import com.funk.hrmanagement.module.salary.vo.SalaryBatchGenerateVO;
import com.funk.hrmanagement.module.salary.vo.SalaryPreviewVO;
import com.funk.hrmanagement.module.salary.entity.SalaryStatutoryRule;
import com.funk.hrmanagement.module.salary.vo.SalaryVO;

import java.time.LocalDate;
import java.util.List;

public interface SalaryService {
    PageResult<SalaryVO> getSalaryAll(PageQuery page);

    SalaryVO getSalaryById(Long id);

    PageResult<SalaryVO> getMyPaidSalaries(PageQuery page, String salaryMonth);

    List<SalaryVO> listMyPaidForExport(String salaryMonth);

    SalaryVO getMySalaryById(Long id);

    /** 按员工+月份预计算底薪与任务奖金 */
    SalaryPreviewVO previewGenerate(SalaryGenerateDTO dto);

    /** 按预览逻辑批量生成，已存在当月记录则跳过 */
    SalaryBatchGenerateVO generateBatch(SalaryBatchGenerateDTO dto);

    void createSalary(SalaryCreateDTO dto);

    void updateSalary(Long id, SalaryUpdateDTO dto);

    void paySalary(Long id, LocalDate payDate);

    void deleteSalary(Long id);

    List<AttendanceDeductRuleVO> listDeductRules();

    void updateDeductRule(Long id, AttendanceDeductRuleUpdateDTO dto);

    void requestRecalculate(Long salaryId, String reason);

    void approveRecalculate(Long salaryId);

    void rejectRecalculate(Long salaryId, String reason);

    Integer getRewardEnabled(String salaryMonth);

    void setRewardEnabled(String salaryMonth, boolean enabled);

    void updateStatutoryRate(String ruleCode, java.math.BigDecimal rate);

    List<SalaryStatutoryRule> listStatutoryRules();
}
