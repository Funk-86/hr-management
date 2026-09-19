package org.example.hrmanagement.module.checklist.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.example.hrmanagement.common.exception.BusinessException;
import org.example.hrmanagement.common.util.SecurityUtil;
import org.example.hrmanagement.module.checklist.entity.ChecklistInstance;
import org.example.hrmanagement.module.checklist.entity.ChecklistTemplate;
import org.example.hrmanagement.module.checklist.mapper.ChecklistInstanceMapper;
import org.example.hrmanagement.module.checklist.mapper.ChecklistTemplateMapper;
import org.example.hrmanagement.module.checklist.service.ChecklistService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ChecklistServiceImpl implements ChecklistService {
    private final ChecklistTemplateMapper templateMapper;
    private final ChecklistInstanceMapper instanceMapper;

    @Override
    public List<ChecklistTemplate> listTemplates(String scene) {
        return templateMapper.selectList(new LambdaQueryWrapper<ChecklistTemplate>()
                .eq(scene != null, ChecklistTemplate::getScene, scene)
                .eq(ChecklistTemplate::getStatus, 1)
                .orderByAsc(ChecklistTemplate::getSortOrder));
    }

    @Override
    public List<ChecklistInstance> listInstances(Long employeeId, String scene) {
        return instanceMapper.selectList(new LambdaQueryWrapper<ChecklistInstance>()
                .eq(ChecklistInstance::getEmployeeId, employeeId)
                .eq(scene != null, ChecklistInstance::getScene, scene)
                .orderByAsc(ChecklistInstance::getId));
    }

    @Override
    @Transactional
    public void startForEmployee(Long employeeId, String scene, String bizRefType, Long bizRefId) {
        Long exist = instanceMapper.selectCount(new LambdaQueryWrapper<ChecklistInstance>()
                .eq(ChecklistInstance::getEmployeeId, employeeId)
                .eq(ChecklistInstance::getScene, scene)
                .eq(ChecklistInstance::getStatus, 0));
        if (exist != null && exist > 0) return;
        List<ChecklistTemplate> templates = listTemplates(scene);
        for (ChecklistTemplate t : templates) {
            ChecklistInstance i = new ChecklistInstance();
            i.setEmployeeId(employeeId);
            i.setScene(scene);
            i.setTemplateId(t.getId());
            i.setItemName(t.getItemName());
            i.setRequiredFlag(t.getRequiredFlag());
            i.setAssigneeRole(t.getAssigneeRole());
            i.setStatus(0);
            i.setBizRefType(bizRefType);
            i.setBizRefId(bizRefId);
            instanceMapper.insert(i);
        }
    }

    @Override
    public void completeItem(Long instanceId) {
        ChecklistInstance i = instanceMapper.selectById(instanceId);
        if (i == null) throw new BusinessException("清单项不存在");
        if (i.getStatus() != null && i.getStatus() != 0) throw new BusinessException("已处理");
        i.setStatus(1);
        try { i.setDoneBy(SecurityUtil.requireEmployeeId()); } catch (Exception ignored) {}
        i.setDoneAt(LocalDateTime.now());
        instanceMapper.updateById(i);
    }
}
