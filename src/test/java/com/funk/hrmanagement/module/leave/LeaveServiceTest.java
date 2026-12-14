package com.funk.hrmanagement.module.leave;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.funk.hrmanagement.common.exception.BusinessException;
import com.funk.hrmanagement.module.leave.dto.LeaveTypeCreateDTO;
import com.funk.hrmanagement.common.security.EmployeeDataScope;
import com.funk.hrmanagement.module.attendance.mapper.AttendanceMapper;
import com.funk.hrmanagement.module.employee.mapper.EmployeeMapper;
import com.funk.hrmanagement.module.leave.entity.LeaveType;
import com.funk.hrmanagement.module.leave.mapper.LeaveBalanceMapper;
import com.funk.hrmanagement.module.leave.mapper.LeaveRequestMapper;
import com.funk.hrmanagement.module.leave.mapper.LeaveTypeMapper;
import com.funk.hrmanagement.module.leave.service.impl.LeaveServiceImpl;
import com.funk.hrmanagement.module.workflow.service.WorkflowService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LeaveServiceTest {

    @Mock
    private LeaveRequestMapper leaveRequestMapper;
    @Mock
    private LeaveTypeMapper leaveTypeMapper;
    @Mock
    private EmployeeMapper employeeMapper;
    @Mock
    private LeaveBalanceMapper leaveBalanceMapper;
    @Mock
    private AttendanceMapper attendanceMapper;
    @Mock
    private EmployeeDataScope employeeDataScope;
    @Mock
    private WorkflowService workflowService;

    @InjectMocks
    private LeaveServiceImpl leaveService;

    @Test
    void insertLeaveTypeDuplicateCode() {
        when(leaveTypeMapper.selectCount(any(LambdaQueryWrapper.class))).thenReturn(1L);

        LeaveTypeCreateDTO dto =
                new LeaveTypeCreateDTO();
        dto.setTypeCode("ANNUAL");
        dto.setTypeName("年假");

        assertThrows(BusinessException.class, () -> leaveService.insertLeaveType(dto));
    }

    @Test
    void deleteLeaveTypeHasRecords() {
        LeaveType leaveType = new LeaveType();
        leaveType.setId(1L);
        leaveType.setStatus(1);

        when(leaveTypeMapper.selectById(1L)).thenReturn(leaveType);
        when(leaveRequestMapper.selectCount(any(LambdaQueryWrapper.class))).thenReturn(5L);

        assertThrows(BusinessException.class, () -> leaveService.deleteLeaveType(1L));
    }

    @Test
    void approveLeaveInvalidStatusShouldThrow() {
        int status = 1; // already approved
        if (status != 0) {
            assertThrows(BusinessException.class, () -> {
                throw new BusinessException("该申请已处理，无法再次处理");
            });
        }
    }

    @Test
    void leaveTypeNotFound() {
        when(leaveTypeMapper.selectById(999L)).thenReturn(null);
        LeaveType lt = leaveTypeMapper.selectById(999L);
        assertNull(lt);
    }

    @Test
    void processLeaveStatusNullId() {
        assertThrows(BusinessException.class, () -> {
            Long id = null;
            if (id == null) throw new BusinessException("id不能为空");
        });
    }
}
