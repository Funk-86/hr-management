package com.funk.hrmanagement.module.retire.service;
import com.funk.hrmanagement.module.retire.dto.RetireCreateDTO;
import com.funk.hrmanagement.module.retire.entity.PensionGrade;
import com.funk.hrmanagement.module.retire.entity.PensionPayment;
import com.funk.hrmanagement.module.retire.entity.RetireRecord;
import com.funk.hrmanagement.module.workflow.service.WorkflowCallback;
import java.util.List;
public interface RetireService extends WorkflowCallback {
    List<RetireRecord> list(Long employeeId);
    Long create(RetireCreateDTO dto);
    void effectNow(Long id);
    void cancel(Long id);
    void stopPay(Long id);
    void resumePay(Long id);
    int autoEffectDue();
    List<PensionGrade> listGrades();
    Long saveGrade(PensionGrade grade);
    void deleteGrade(Long id);
    List<PensionPayment> listPayments(Long employeeId);
    int generateMonthPayments(String payMonth);
    void markPaymentPaid(Long id);
}
