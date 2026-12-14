package com.funk.hrmanagement.module.leave.service;

import com.funk.hrmanagement.common.dto.PageQuery;
import com.funk.hrmanagement.common.result.PageResult;
import com.funk.hrmanagement.module.leave.dto.LeaveBalanceInitDTO;
import com.funk.hrmanagement.module.leave.dto.LeaveRequestCreateDTO;
import com.funk.hrmanagement.module.leave.dto.LeaveTypeCreateDTO;
import com.funk.hrmanagement.module.leave.dto.LeaveTypeUpdateDTO;
import com.funk.hrmanagement.module.leave.vo.LeaveBalanceVO;
import com.funk.hrmanagement.module.leave.vo.LeaveRequestVO;
import com.funk.hrmanagement.module.leave.vo.LeaveTypeVO;

import java.util.List;

public interface LeaveService extends LeaveWorkflowSupport {
    List<LeaveTypeVO> getLeaveType();
    void insertLeaveType(LeaveTypeCreateDTO dto);
    void updateLeaveType(Long id, LeaveTypeUpdateDTO dto);
    void deleteLeaveType(Long id);
    void requestLeave(LeaveRequestCreateDTO dto);
    LeaveRequestVO getLeaveRequestById(Long id);
    void approveLeave(Long id, String approveRemark);
    void rejectLeave(Long id, String approveRemark);
    void cancelLeave(Long id, String approveRemark);
    PageResult<LeaveRequestVO> getLeaveRequest(PageQuery page);

    List<LeaveBalanceVO> getMyBalances(Integer year);

    List<LeaveBalanceVO> listBalances(Long employeeId, Integer year);

    void initBalances(LeaveBalanceInitDTO dto);

    /** 只给一名新员工补当年额度，不扫描全库 */
    void initBalancesForEmployee(Long employeeId, Integer year);
}
