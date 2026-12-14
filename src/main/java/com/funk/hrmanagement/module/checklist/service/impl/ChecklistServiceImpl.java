package com.funk.hrmanagement.module.checklist.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import com.funk.hrmanagement.common.exception.BusinessException;
import com.funk.hrmanagement.common.util.SecurityUtil;
import com.funk.hrmanagement.module.checklist.entity.ChecklistInstance;
import com.funk.hrmanagement.module.checklist.entity.ChecklistTemplate;
import com.funk.hrmanagement.module.checklist.mapper.ChecklistInstanceMapper;
import com.funk.hrmanagement.module.checklist.mapper.ChecklistTemplateMapper;
import com.funk.hrmanagement.module.checklist.service.ChecklistService;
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
        assertCanComplete(i.getAssigneeRole());
        i.setStatus(1);
        try { i.setDoneBy(SecurityUtil.requireEmployeeId()); } catch (Exception ignored) {}
        i.setDoneAt(LocalDateTime.now());
        instanceMapper.updateById(i);
    }

    /** 清单项仅允许指定角色、超管或 HR 管理员勾完成 */
    private void assertCanComplete(String assigneeRole) {
        if (SecurityUtil.isSuperAdmin() || SecurityUtil.hasRole("HR_ADMIN")) {
            return;
        }
        if (assigneeRole == null || assigneeRole.isBlank()) {
            if (!SecurityUtil.isHrStaff() && !SecurityUtil.hasRole("EMPLOYEE") && !SecurityUtil.hasRole("DEPT_MANAGER")) {
                throw new BusinessException("无权完成该清单项");
            }
            return;
        }
        if ("EMPLOYEE".equalsIgnoreCase(assigneeRole)) {
            if (!SecurityUtil.hasRole("EMPLOYEE") && !SecurityUtil.isHrStaff()) {
                throw new BusinessException("该清单项需员工本人或 HR 完成");
            }
            return;
        }
        if (!SecurityUtil.hasRole(assigneeRole) && !SecurityUtil.isHrStaff()) {
            throw new BusinessException("该清单项需角色 " + assigneeRole + " 完成");
        }
    }
}
