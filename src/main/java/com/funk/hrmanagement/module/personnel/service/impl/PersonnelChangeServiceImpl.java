package com.funk.hrmanagement.module.personnel.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.funk.hrmanagement.module.workflow.vo.WfProgressVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.funk.hrmanagement.common.exception.BusinessException;
import com.funk.hrmanagement.common.result.PageResult;
import com.funk.hrmanagement.common.util.SecurityUtil;
import com.funk.hrmanagement.common.security.EmployeeDataScope;
import com.funk.hrmanagement.module.checklist.service.ChecklistService;
import com.funk.hrmanagement.module.department.entity.Department;
import com.funk.hrmanagement.module.department.mapper.DepartmentMapper;
import com.funk.hrmanagement.module.document.entity.EmployeeDocument;
import com.funk.hrmanagement.module.document.mapper.EmployeeDocumentMapper;
import com.funk.hrmanagement.module.employee.entity.Employee;
import com.funk.hrmanagement.module.employee.mapper.EmployeeMapper;
import com.funk.hrmanagement.module.employee.service.EmployeeService;
import com.funk.hrmanagement.module.personnel.dto.PersonnelApproveDTO;
import com.funk.hrmanagement.module.personnel.dto.PersonnelChangeCreateDTO;
import com.funk.hrmanagement.module.personnel.dto.PersonnelChangeQueryDTO;
import com.funk.hrmanagement.module.personnel.entity.PersonnelChange;
import com.funk.hrmanagement.module.personnel.mapper.PersonnelChangeMapper;
import com.funk.hrmanagement.module.personnel.service.PersonnelChangeService;
import com.funk.hrmanagement.module.personnel.vo.PersonnelChangeVO;
import com.funk.hrmanagement.module.position.entity.Position;
import com.funk.hrmanagement.module.position.mapper.PositionMapper;
import com.funk.hrmanagement.module.position.roledict.service.PositionRoleDictService;
import com.funk.hrmanagement.module.salary.entity.SalaryBaseDict;
import com.funk.hrmanagement.module.salary.mapper.SalaryBaseDictMapper;
import com.funk.hrmanagement.module.workflow.constant.WfBizType;
import com.funk.hrmanagement.module.workflow.service.WorkflowService;
import com.funk.hrmanagement.module.workflow.service.WorkflowRouting;
import com.funk.hrmanagement.module.workflow.service.WorkflowEffects;
import com.funk.hrmanagement.module.workflow.mapper.WfTaskMapper;
import com.funk.hrmanagement.module.workflow.entity.WfTask;
import com.funk.hrmanagement.module.auth.entity.User;
import com.funk.hrmanagement.module.auth.mapper.UserMapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.funk.hrmanagement.module.workflow.service.ApprovalPolicy;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class PersonnelChangeServiceImpl implements PersonnelChangeService {

    private static final Map<Integer, String> TYPE_LABEL = Map.of(
            1, "调岗", 2, "调薪", 3, "离职", 4, "入职完善");
    private static final Map<Integer, String> STATUS_LABEL = Map.of(
            0, "待审批", 1, "已通过", 2, "已拒绝", 3, "已撤销", 4, "已生效");

    private final PersonnelChangeMapper changeMapper;
    private final EmployeeMapper employeeMapper;
    private final EmployeeDataScope employeeDataScope;
    private final DepartmentMapper departmentMapper;
    private final PositionMapper positionMapper;
    private final SalaryBaseDictMapper salaryBaseDictMapper;
    private final EmployeeDocumentMapper documentMapper;
    private final PositionRoleDictService positionRoleDictService;
    private final EmployeeService employeeService;
    private final WorkflowRouting routing;
    private final WorkflowEffects effects;
    private final WfTaskMapper tasks;
    private final UserMapper users;

    @Autowired
    @Lazy
    private WorkflowService workflowService;
    @Autowired
    private ChecklistService checklistService;

    @Override
    public PageResult<PersonnelChangeVO> page(PersonnelChangeQueryDTO query) {
        Set<Long> scoped = resolveScopedEmployeeIds();
        if (scoped != null && scoped.isEmpty()) {
            return PageResult.empty(query);
        }
        if (query.getEmployeeId() != null && scoped != null && !scoped.contains(query.getEmployeeId())) {
            return PageResult.empty(query);
        }

        LambdaQueryWrapper<PersonnelChange> wrapper = new LambdaQueryWrapper<PersonnelChange>()
                .in(scoped != null, PersonnelChange::getEmployeeId, scoped)
                .eq(query.getEmployeeId() != null, PersonnelChange::getEmployeeId, query.getEmployeeId())
                .eq(query.getChangeType() != null, PersonnelChange::getChangeType, query.getChangeType())
                .eq(query.getStatus() != null, PersonnelChange::getStatus, query.getStatus())
                .orderByDesc(PersonnelChange::getCreatedAt, PersonnelChange::getId);

        IPage<PersonnelChange> iPage = changeMapper.selectPage(
                new Page<>(query.getPageNum(), query.getPageSize()), wrapper);
        if (iPage.getRecords() == null || iPage.getRecords().isEmpty()) {
            return PageResult.of(iPage, List.of());
        }
        List<PersonnelChangeVO> vos = toVos(iPage.getRecords());
        return PageResult.of(iPage, vos);
    }

    @Override
    public PersonnelChangeVO getDetail(Long id) {
        PersonnelChange change = requireChange(id);
        assertCanView(change.getEmployeeId());
        return toVos(List.of(change)).get(0);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long create(PersonnelChangeCreateDTO dto) {
        if (dto.getChangeType() == null || dto.getChangeType() < 1 || dto.getChangeType() > 4) {
            throw new BusinessException("异动类型无效");
        }
        Employee emp = employeeMapper.selectOne(new LambdaQueryWrapper<Employee>()
                .eq(Employee::getId, dto.getEmployeeId()).last("FOR UPDATE"));
        if (emp == null) {
            throw new BusinessException("员工不存在");
        }
        if (!Integer.valueOf(1).equals(emp.getStatus()) && !Integer.valueOf(2).equals(emp.getStatus())) {
            throw new BusinessException("仅在职或试用员工可以办理人事异动");
        }
        assertCanApply(emp, dto.getChangeType());

        Long pending = changeMapper.selectCount(
                new LambdaQueryWrapper<PersonnelChange>()
                        .eq(PersonnelChange::getEmployeeId, dto.getEmployeeId())
                        .eq(PersonnelChange::getChangeType, dto.getChangeType())
                        .in(PersonnelChange::getStatus, 0, 1));
        if (pending != null && pending > 0) {
            throw new BusinessException("该员工已有同类型待处理异动单");
        }

        PersonnelChange change = new PersonnelChange();
        change.setChangeType(dto.getChangeType());
        change.setEmployeeId(dto.getEmployeeId());
        change.setFromDeptId(emp.getDeptId());
        change.setFromPositionId(emp.getPositionId());
        change.setOldSalary(resolveCurrentSalary(emp));
        change.setReason(dto.getReason());
        change.setEffectiveDate(dto.getEffectiveDate() != null ? dto.getEffectiveDate() : LocalDate.now());
        change.setApplicantId(SecurityUtil.requireEmployeeId());
        change.setStatus(0);

        switch (dto.getChangeType()) {
            case 1 -> {
                if (dto.getToDeptId() == null || dto.getToPositionId() == null) {
                    throw new BusinessException("调岗需指定目标部门与岗位");
                }
                requireDept(dto.getToDeptId());
                requirePosition(dto.getToPositionId(), dto.getToDeptId());
                change.setToDeptId(dto.getToDeptId());
                change.setToPositionId(dto.getToPositionId());
            }
            case 2 -> {
                if (dto.getNewSalary() == null || dto.getNewSalary().compareTo(BigDecimal.ZERO) <= 0) {
                    throw new BusinessException("请填写有效的新底薪");
                }
                change.setNewSalary(dto.getNewSalary());
                change.setToDeptId(emp.getDeptId());
                change.setToPositionId(emp.getPositionId());
            }
            case 3 -> {
                if (emp.getStatus() != null && emp.getStatus() == 3) {
                    throw new BusinessException("员工已离职");
                }
                change.setToDeptId(emp.getDeptId());
                change.setToPositionId(emp.getPositionId());
            }
            case 4 -> {
                change.setToDeptId(emp.getDeptId());
                change.setToPositionId(emp.getPositionId());
            }
            default -> throw new BusinessException("异动类型无效");
        }

        changeMapper.insert(change);
        if (dto.getChangeType() == 4) {
            checklistService.startForEmployee(change.getEmployeeId(), "ONBOARD", "PERSONNEL", change.getId());
        } else if (dto.getChangeType() == 3) {
            checklistService.startForEmployee(change.getEmployeeId(), "OFFBOARD", "PERSONNEL", change.getId());
        }
        workflowService.startTwoLevel(WfBizType.PERSONNEL, change.getId(),
                change.getEmployeeId(), ApprovalPolicy.personnelRole(change.getChangeType()));
        return change.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void approve(Long id, PersonnelApproveDTO dto) {
        workflowService.approveTask(WfBizType.PERSONNEL, id, dto.getTaskId(),
                Boolean.TRUE.equals(dto.getApproved()), dto.getApproveRemark());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancel(Long id) {
        tasks.lockFlow(WfBizType.PERSONNEL, id);
        PersonnelChange change = lockChange(id);
        if (!canCancel(change)) throw new BusinessException("仅申请人可撤回待审申请，待生效单由对应人事处理");
        change.setStatus(3);
        changeMapper.updateById(change);
        workflowService.cancelFlow(WfBizType.PERSONNEL, id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void onWorkflowApproved(Long bizId, String remark) {
        PersonnelChange change = requireChange(bizId);
        if (!Integer.valueOf(0).equals(change.getStatus())) {
            throw new BusinessException("人事单已处理或已撤销");
        }
        change.setStatus(1);
        try {
            change.setApproverId(SecurityUtil.requireEmployeeId());
        } catch (Exception ignored) {
            // 定时/系统调用路径
        }
        change.setApproveRemark(remark);
        change.setApprovedAt(LocalDateTime.now());
        if (change.getEffectiveDate() == null) {
            change.setEffectiveDate(LocalDate.now());
        }
        changeMapper.updateById(change);
        if (!change.getEffectiveDate().isAfter(LocalDate.now())) {
            effectInternal(change, true);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void onWorkflowRejected(Long bizId, String remark) {
        PersonnelChange change = requireChange(bizId);
        if (!Integer.valueOf(0).equals(change.getStatus())) {
            throw new BusinessException("人事单已处理或已撤销");
        }
        change.setStatus(2);
        try {
            change.setApproverId(SecurityUtil.requireEmployeeId());
        } catch (Exception ignored) {
        }
        change.setApproveRemark(remark);
        change.setApprovedAt(LocalDateTime.now());
        changeMapper.updateById(change);
    }

    @Override
    public int autoEffectDue() {
        List<Long> due = changeMapper.selectList(new LambdaQueryWrapper<PersonnelChange>()
                .select(PersonnelChange::getId).eq(PersonnelChange::getStatus, 1)
                .le(PersonnelChange::getEffectiveDate, LocalDate.now())).stream().map(PersonnelChange::getId).toList();
        return effects.execute(WfBizType.PERSONNEL, due, id -> effectInternal(lockChange(id), true));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void effect(Long id) {
        tasks.lockFlow(WfBizType.PERSONNEL, id);
        PersonnelChange change = lockChange(id);
        if (!canEffect(change)) throw new BusinessException("仅负责该类异动的人事可以执行生效");
        effectInternal(change, false);
    }

    private void effectInternal(PersonnelChange change, boolean system) {
        if (!Integer.valueOf(1).equals(change.getStatus())) throw new BusinessException("异动单不在待生效状态");
        Employee emp = employeeMapper.selectById(change.getEmployeeId());
        if (emp == null) {
            throw new BusinessException("员工不存在");
        }

        switch (change.getChangeType()) {
            case 1 -> {
                requireDept(change.getToDeptId());
                requirePosition(change.getToPositionId(), change.getToDeptId());
                emp.setDeptId(change.getToDeptId());
                emp.setPositionId(change.getToPositionId());
                employeeMapper.updateById(emp);
                String targetRole = positionRoleDictService.resolveRoleCode(change.getToPositionId());
                employeeService.replaceAssignableRole(emp.getId(), StringUtils.hasText(targetRole) ? targetRole : "EMPLOYEE");
                routing.employeeChanged(emp);
            }
            case 2 -> {
                emp.setBaseSalary(change.getNewSalary());
                employeeMapper.updateById(emp);
            }
            case 3 -> {
                emp.setStatus(3);
                emp.setLeaveDate(change.getEffectiveDate() != null ? change.getEffectiveDate() : LocalDate.now());
                employeeMapper.updateById(emp);
                users.update(null, new LambdaUpdateWrapper<User>().eq(User::getEmployeeId, emp.getId()).set(User::getStatus, 0));
                routing.employeeChanged(emp);
            }
            case 4 -> {
                Long contractCount = documentMapper.selectCount(
                        new LambdaQueryWrapper<EmployeeDocument>()
                                .eq(EmployeeDocument::getEmployeeId, emp.getId())
                                .in(EmployeeDocument::getDocType, 1, 2));
                if (contractCount == null || contractCount == 0) {
                    throw new BusinessException("入职完善需先在文档管理上传劳动合同或保密协议");
                }
                if (emp.getStatus() != null && emp.getStatus() == 2
                        && emp.getProbationEnd() != null
                        && !emp.getProbationEnd().isAfter(LocalDate.now())) {
                    emp.setStatus(1);
                    employeeMapper.updateById(emp);
                } else if (StringUtils.hasText(change.getReason())) {
                    String remark = StringUtils.hasText(emp.getRemark())
                            ? emp.getRemark() + "；入职完善：" + change.getReason()
                            : "入职完善：" + change.getReason();
                    emp.setRemark(remark.length() > 500 ? remark.substring(0, 500) : remark);
                    employeeMapper.updateById(emp);
                }
            }
            default -> throw new BusinessException("异动类型无效");
        }

        change.setStatus(4);
        change.setEffectedAt(LocalDateTime.now());
        if (!system) {
            try {
                change.setEffectedBy(SecurityUtil.requireEmployeeId());
            } catch (Exception ignored) {
            }
        }
        if (change.getEffectiveDate() == null) {
            change.setEffectiveDate(LocalDate.now());
        }
        changeMapper.updateById(change);
        workflowService.effectApplied(WfBizType.PERSONNEL, change.getId());
    }

    private Set<Long> resolveScopedEmployeeIds() {
        if (SecurityUtil.isHrStaff()) {
            return null;
        }
        Long myId = SecurityUtil.requireEmployeeId();
        Set<Long> ids = new HashSet<>();
        ids.add(myId);
        if (SecurityUtil.isManagerUp()) {
            Employee me = employeeMapper.selectById(myId);
            if (me != null && me.getDeptId() != null) {
                employeeMapper.selectList(
                                new LambdaQueryWrapper<Employee>().in(Employee::getDeptId, employeeDataScope.managedDepartments()))
                        .forEach(e -> ids.add(e.getId()));
            }
        }
        return ids;
    }

    private void assertCanView(Long employeeId) {
        Set<Long> scoped = resolveScopedEmployeeIds();
        if (scoped != null && !scoped.contains(employeeId)) {
            throw new BusinessException("无权查看该异动单");
        }
    }

    private void assertCanApply(Employee emp, Integer changeType) {
        Long myId = SecurityUtil.requireEmployeeId();
        if (Objects.equals(emp.getId(), myId)) return;
        if (SecurityUtil.isHrStaff()) {
            if (!ApprovalPolicy.administers(ApprovalPolicy.personnelRole(changeType))) {
                throw new BusinessException("仅对应职能的人事可代他人发起这类申请");
            }
            return;
        }
        if (!SecurityUtil.isManagerUp()) {
            throw new BusinessException("无权发起异动");
        }
        Employee me = employeeMapper.selectById(myId);
        if (me == null || !employeeDataScope.covers(emp.getDeptId())) {
            throw new BusinessException("只能为管理范围内的员工发起异动");
        }
    }

    private boolean canCancel(PersonnelChange c) {
        if (Integer.valueOf(0).equals(c.getStatus())) {
            return SecurityUtil.isSuperAdmin()
                    || (SecurityUtil.getEmployeeId() != null && SecurityUtil.getEmployeeId().equals(c.getApplicantId()));
        }
        return canEffect(c);
    }

    private boolean canEffect(PersonnelChange c) {
        return Integer.valueOf(1).equals(c.getStatus())
                && !Objects.equals(SecurityUtil.getEmployeeId(), c.getEmployeeId())
                && ApprovalPolicy.administers(ApprovalPolicy.personnelRole(c.getChangeType()));
    }

    private PersonnelChange lockChange(Long id) {
        PersonnelChange c = changeMapper.selectOne(new LambdaQueryWrapper<PersonnelChange>()
                .eq(PersonnelChange::getId, id).last("FOR UPDATE"));
        if (c == null) throw new BusinessException("异动单不存在");
        return c;
    }

    private PersonnelChange requireChange(Long id) {
        if (id == null) {
            throw new BusinessException("异动单ID不能为空");
        }
        PersonnelChange change = changeMapper.selectById(id);
        if (change == null) {
            throw new BusinessException("异动单不存在");
        }
        return change;
    }

    private void requireDept(Long deptId) {
        Department department = deptId == null ? null : departmentMapper.selectById(deptId);
        if (department == null || !Integer.valueOf(1).equals(department.getStatus())) {
            throw new BusinessException("目标部门不存在或已禁用");
        }
    }

    private void requirePosition(Long positionId, Long deptId) {
        Position p = positionMapper.selectById(positionId);
        if (p == null || !Integer.valueOf(1).equals(p.getStatus())) {
            throw new BusinessException("目标岗位不存在或已禁用");
        }
        if (!Objects.equals(p.getDeptId(), deptId)) {
            throw new BusinessException("目标岗位不属于目标部门");
        }
    }

    private BigDecimal resolveCurrentSalary(Employee emp) {
        if (emp.getBaseSalary() != null) {
            return emp.getBaseSalary();
        }
        if (emp.getPositionId() == null) {
            return null;
        }
        SalaryBaseDict dict = salaryBaseDictMapper.selectOne(
                new LambdaQueryWrapper<SalaryBaseDict>()
                        .eq(SalaryBaseDict::getPositionId, emp.getPositionId())
                        .eq(SalaryBaseDict::getStatus, 1)
                        .last("LIMIT 1"));
        return dict == null ? null : dict.getBaseSalary();
    }

    private List<PersonnelChangeVO> toVos(List<PersonnelChange> list) {
        Set<Long> empIds = new HashSet<>();
        Set<Long> deptIds = new HashSet<>();
        Set<Long> posIds = new HashSet<>();
        for (PersonnelChange c : list) {
            if (c.getEmployeeId() != null) empIds.add(c.getEmployeeId());
            if (c.getApplicantId() != null) empIds.add(c.getApplicantId());
            if (c.getApproverId() != null) empIds.add(c.getApproverId());
            if (c.getFromDeptId() != null) deptIds.add(c.getFromDeptId());
            if (c.getToDeptId() != null) deptIds.add(c.getToDeptId());
            if (c.getFromPositionId() != null) posIds.add(c.getFromPositionId());
            if (c.getToPositionId() != null) posIds.add(c.getToPositionId());
        }
        Map<Long, Employee> empMap = empIds.isEmpty() ? Map.of()
                : employeeMapper.selectBatchIds(empIds).stream()
                .collect(Collectors.toMap(Employee::getId, e -> e, (a, b) -> a));
        Map<Long, String> deptNames = deptIds.isEmpty() ? Map.of()
                : departmentMapper.selectBatchIds(deptIds).stream()
                .collect(Collectors.toMap(Department::getId, Department::getDeptName, (a, b) -> a));
        Map<Long, String> posNames = posIds.isEmpty() ? Map.of()
                : positionMapper.selectBatchIds(posIds).stream()
                .collect(Collectors.toMap(Position::getId, Position::getPositionName, (a, b) -> a));
        Map<Long, String> positionRoleMap = positionRoleDictService.resolveRoleCodes(posIds);

        Set<Long> onboardEmpIds = list.stream()
                .filter(c -> Objects.equals(c.getChangeType(), 4))
                .map(PersonnelChange::getEmployeeId)
                .collect(Collectors.toSet());
        Map<Long, Long> docCountMap = new java.util.HashMap<>();
        if (!onboardEmpIds.isEmpty()) {
            List<EmployeeDocument> docs = documentMapper.selectList(
                    new LambdaQueryWrapper<EmployeeDocument>()
                            .in(EmployeeDocument::getEmployeeId, onboardEmpIds)
                            .in(EmployeeDocument::getDocType, 1, 2));
            for (EmployeeDocument d : docs) {
                docCountMap.merge(d.getEmployeeId(), 1L, Long::sum);
            }
        }

        List<PersonnelChangeVO> vos = list.stream().map(c -> {
            PersonnelChangeVO vo = new PersonnelChangeVO();
            vo.setId(c.getId());
            vo.setChangeType(c.getChangeType());
            vo.setChangeTypeLabel(TYPE_LABEL.get(c.getChangeType()));
            vo.setEmployeeId(c.getEmployeeId());
            Employee emp = empMap.get(c.getEmployeeId());
            if (emp != null) {
                vo.setEmployeeName(emp.getName());
                vo.setEmpNo(emp.getEmpNo());
            }
            vo.setFromDeptId(c.getFromDeptId());
            vo.setFromDeptName(deptNames.get(c.getFromDeptId()));
            vo.setToDeptId(c.getToDeptId());
            vo.setToDeptName(deptNames.get(c.getToDeptId()));
            vo.setFromPositionId(c.getFromPositionId());
            vo.setFromPositionName(posNames.get(c.getFromPositionId()));
            vo.setToPositionId(c.getToPositionId());
            vo.setToPositionName(posNames.get(c.getToPositionId()));
            vo.setOldSalary(c.getOldSalary());
            vo.setNewSalary(c.getNewSalary());
            vo.setEffectiveDate(c.getEffectiveDate());
            vo.setReason(c.getReason());
            vo.setStatus(c.getStatus());
            vo.setStatusLabel(STATUS_LABEL.get(c.getStatus()));
            vo.setApplicantId(c.getApplicantId());
            Employee applicant = empMap.get(c.getApplicantId());
            vo.setApplicantName(applicant != null ? applicant.getName() : null);
            vo.setApproverId(c.getApproverId());
            Employee approver = empMap.get(c.getApproverId());
            vo.setApproverName(approver != null ? approver.getName() : null);
            vo.setApproveRemark(c.getApproveRemark());
            vo.setApprovedAt(c.getApprovedAt());
            vo.setEffectedAt(c.getEffectedAt());
            vo.setCreatedAt(c.getCreatedAt());
            if (Objects.equals(c.getChangeType(), 4)) {
                vo.setContractDocCount(docCountMap.getOrDefault(c.getEmployeeId(), 0L).intValue());
            }
            if (Objects.equals(c.getChangeType(), 1)) {
                vo.setFromRoleCode(positionRoleMap.get(c.getFromPositionId()));
                vo.setToRoleCode(positionRoleMap.get(c.getToPositionId()));
            }
            vo.setCancellableByMe(canCancel(c));
            vo.setEffectiveByMe(canEffect(c));
            vo.setActionableByMe(Boolean.FALSE);
            return vo;
        }).toList();
        Set<Long> pendingIds = vos.stream()
                .filter(v -> v.getStatus() != null && v.getStatus() == 0)
                .map(PersonnelChangeVO::getId)
                .collect(Collectors.toSet());
        if (!pendingIds.isEmpty() && workflowService != null) {
            Map<Long, WfProgressVO> progress =
                    workflowService.describeCurrentBatch(WfBizType.PERSONNEL, pendingIds);
            for (PersonnelChangeVO vo : vos) {
                WfProgressVO p = progress.get(vo.getId());
                if (p != null) {
                    vo.setActionableByMe(Boolean.TRUE.equals(p.getActionableByMe()));
                    vo.setCurrentTaskId(p.getTaskId());
                    vo.setCurrentNodeLabel(p.getNodeLabel());
                    vo.setCurrentAssigneeHint(p.getAssigneeHint());
                }
            }
        }
        List<Long> waiting = vos.stream().filter(v -> Integer.valueOf(1).equals(v.getStatus()))
                .map(PersonnelChangeVO::getId).toList();
        Map<Long, String> failures = new HashMap<>();
        if (!waiting.isEmpty()) {
            tasks.selectList(new LambdaQueryWrapper<WfTask>().eq(WfTask::getBizType, WfBizType.PERSONNEL)
                    .in(WfTask::getBizId, waiting).eq(WfTask::getEffectState, "FAILED"))
                    .forEach(t -> failures.put(t.getBizId(), t.getEffectNote()));
        }
        for (PersonnelChangeVO vo : vos) {
            vo.setEffectNote(failures.get(vo.getId()));
            boolean visible = ApprovalPolicy.canSeeSalary(vo.getEmployeeId())
                    || (vo.getChangeType() == 2 && (Boolean.TRUE.equals(vo.getActionableByMe())
                    || Objects.equals(vo.getApplicantId(), SecurityUtil.getEmployeeId())));
            vo.setSalaryVisible(visible);
            if (!visible) {
                vo.setOldSalary(null);
                vo.setNewSalary(null);
                if (vo.getChangeType() == 2) {
                    vo.setReason(null);
                    vo.setApproveRemark(null);
                    vo.setEffectNote(null);
                }
            }
        }
        return vos;
    }
}
