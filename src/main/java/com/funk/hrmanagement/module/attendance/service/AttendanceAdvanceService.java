package com.funk.hrmanagement.module.attendance.service;

import com.funk.hrmanagement.common.result.PageResult;
import com.funk.hrmanagement.module.attendance.dto.AttendanceAdvanceQueryDTO;
import com.funk.hrmanagement.module.attendance.dto.AttendanceAppealCreateDTO;
import com.funk.hrmanagement.module.attendance.dto.FieldWorkCreateDTO;
import com.funk.hrmanagement.module.attendance.dto.OvertimeCreateDTO;
import com.funk.hrmanagement.module.attendance.vo.AttendanceAppealVO;
import com.funk.hrmanagement.module.attendance.vo.FieldWorkRequestVO;
import com.funk.hrmanagement.module.attendance.vo.OvertimeRequestVO;

public interface AttendanceAdvanceService extends AttendanceWorkflowSupport {
    void createOvertime(OvertimeCreateDTO dto);
    PageResult<OvertimeRequestVO> listOvertime(AttendanceAdvanceQueryDTO query);
    void approveOvertime(Long id, String remark);
    void rejectOvertime(Long id, String remark);
    void cancelOvertime(Long id);

    void createAppeal(AttendanceAppealCreateDTO dto);
    PageResult<AttendanceAppealVO> listAppeals(AttendanceAdvanceQueryDTO query);
    void approveAppeal(Long id, String remark);
    void rejectAppeal(Long id, String remark);
    void cancelAppeal(Long id);

    void createFieldWork(FieldWorkCreateDTO dto);
    PageResult<FieldWorkRequestVO> listFieldWork(AttendanceAdvanceQueryDTO query);
    void approveFieldWork(Long id, String remark);
    void rejectFieldWork(Long id, String remark);
    void cancelFieldWork(Long id);
}
