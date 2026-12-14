package com.funk.hrmanagement.module.personnel.service;

import com.funk.hrmanagement.common.result.PageResult;
import com.funk.hrmanagement.module.personnel.dto.PersonnelApproveDTO;
import com.funk.hrmanagement.module.personnel.dto.PersonnelChangeCreateDTO;
import com.funk.hrmanagement.module.personnel.dto.PersonnelChangeQueryDTO;
import com.funk.hrmanagement.module.personnel.vo.PersonnelChangeVO;

public interface PersonnelChangeService extends PersonnelWorkflowSupport {

    PageResult<PersonnelChangeVO> page(PersonnelChangeQueryDTO query);

    PersonnelChangeVO getDetail(Long id);

    Long create(PersonnelChangeCreateDTO dto);

    void approve(Long id, PersonnelApproveDTO dto);

    void cancel(Long id);

    /** 审批通过后生效：回写员工档案 */
    void effect(Long id);
}
