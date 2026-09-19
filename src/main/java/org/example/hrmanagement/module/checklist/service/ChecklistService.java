package org.example.hrmanagement.module.checklist.service;
import org.example.hrmanagement.module.checklist.entity.ChecklistInstance;
import org.example.hrmanagement.module.checklist.entity.ChecklistTemplate;
import java.util.List;
public interface ChecklistService {
    List<ChecklistTemplate> listTemplates(String scene);
    List<ChecklistInstance> listInstances(Long employeeId, String scene);
    void startForEmployee(Long employeeId, String scene, String bizRefType, Long bizRefId);
    void completeItem(Long instanceId);
}
