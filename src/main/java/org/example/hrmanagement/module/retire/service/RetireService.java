package org.example.hrmanagement.module.retire.service;
import org.example.hrmanagement.module.retire.dto.RetireCreateDTO;
import org.example.hrmanagement.module.retire.entity.PensionGrade;
import org.example.hrmanagement.module.retire.entity.PensionPayment;
import org.example.hrmanagement.module.retire.entity.RetireRecord;
import org.example.hrmanagement.module.workflow.service.WorkflowCallback;
import java.util.List;
public interface RetireService extends WorkflowCallback {
    List<RetireRecord> list(Long employeeId);
    Long create(RetireCreateDTO dto);
    void effectNow(Long id);
    int autoEffectDue();
    List<PensionGrade> listGrades();
    Long saveGrade(PensionGrade grade);
    void deleteGrade(Long id);
    List<PensionPayment> listPayments(Long employeeId);
    int generateMonthPayments(String payMonth);
}
