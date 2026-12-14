package com.funk.hrmanagement.module.employee.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.funk.hrmanagement.common.util.SeniorityUtil;
import lombok.extern.slf4j.Slf4j;
import com.funk.hrmanagement.common.dto.PageQuery;
import com.funk.hrmanagement.common.exception.BusinessException;
import com.funk.hrmanagement.common.file.AvatarService;
import com.funk.hrmanagement.common.result.PageResult;
import com.funk.hrmanagement.common.security.EmployeeDataScope;
import com.funk.hrmanagement.common.util.SecurityUtil;
import com.funk.hrmanagement.module.auth.entity.Role;
import com.funk.hrmanagement.module.auth.entity.User;
import com.funk.hrmanagement.module.auth.entity.UserRole;
import com.funk.hrmanagement.module.auth.mapper.RoleMapper;
import com.funk.hrmanagement.module.auth.mapper.UserMapper;
import com.funk.hrmanagement.module.auth.mapper.UserRoleMapper;
import com.funk.hrmanagement.module.department.entity.Department;
import com.funk.hrmanagement.module.department.mapper.DepartmentMapper;
import com.alibaba.excel.EasyExcel;
import jakarta.servlet.http.HttpServletResponse;
import com.funk.hrmanagement.common.excel.ExcelExportHelper;
import com.funk.hrmanagement.module.employee.dto.EmployeeCreateDTO;
import com.funk.hrmanagement.module.employee.dto.EmployeeUpdateDTO;
import com.funk.hrmanagement.module.employee.entity.Employee;
import com.funk.hrmanagement.module.employee.excel.EmployeeImportRow;
import com.funk.hrmanagement.module.employee.mapper.EmployeeMapper;
import com.funk.hrmanagement.module.employee.service.EmployeeService;
import com.funk.hrmanagement.module.employee.vo.EmployeeImportFailureVO;
import com.funk.hrmanagement.module.employee.vo.EmployeeImportResultVO;
import com.funk.hrmanagement.module.employee.vo.EmployeeVO;
import com.funk.hrmanagement.module.position.entity.Position;
import com.funk.hrmanagement.module.position.mapper.PositionMapper;
import com.funk.hrmanagement.module.position.roledict.service.PositionRoleDictService;
import com.funk.hrmanagement.module.checklist.service.ChecklistService;
import com.funk.hrmanagement.module.leave.service.LeaveService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
public class EmployeeServiceImpl implements EmployeeService {
    private final EmployeeMapper employeeMapper;
    private final DepartmentMapper departmentMapper;
    private final PositionMapper positionMapper;
    private final UserMapper userMapper;
    private final RoleMapper roleMapper;
    private final UserRoleMapper userRoleMapper;
    private final PasswordEncoder passwordEncoder;
    private final AvatarService avatarService;
    private final EmployeeDataScope employeeDataScope;
    private final PositionRoleDictService positionRoleDictService;
    private final TransactionTemplate transactionTemplate;

    @Autowired
    @Lazy
    private ChecklistService checklistService;
    @Autowired
    @Lazy
    private LeaveService leaveService;

    private static final int EXPORT_LIMIT = 5000;
    private static final String DEFAULT_IMPORT_PASSWORD = "Emp@123456";
    private static final List<String> ASSIGNABLE_ROLE_PRIORITY = List.of(
            "HR_ADMIN", "HR_ER", "HR_COMP", "HR_SSC", "INTERVIEWER", "DEPT_MANAGER", "EMPLOYEE");

    public EmployeeServiceImpl(
            EmployeeMapper employeeMapper,
            DepartmentMapper departmentMapper,
            PositionMapper positionMapper,
            UserMapper userMapper,
            RoleMapper roleMapper,
            UserRoleMapper userRoleMapper,
            PasswordEncoder passwordEncoder,
            AvatarService avatarService,
            EmployeeDataScope employeeDataScope,
            PositionRoleDictService positionRoleDictService,
            PlatformTransactionManager transactionManager) {
        this.employeeMapper = employeeMapper;
        this.departmentMapper = departmentMapper;
        this.positionMapper = positionMapper;
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
        this.userRoleMapper = userRoleMapper;
        this.passwordEncoder = passwordEncoder;
        this.avatarService = avatarService;
        this.employeeDataScope = employeeDataScope;
        this.positionRoleDictService = positionRoleDictService;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Override
    public PageResult<EmployeeVO> list(
            PageQuery page, Long deptId, Integer status, String keyword, String roleCode) {
        LambdaQueryWrapper<Employee> wrapper = buildListWrapper(deptId, status, keyword, roleCode);

        IPage<Employee> iPage = employeeMapper.selectPage(
                new Page<>(page.getPageNum(), page.getPageSize()), wrapper);

        List<Employee> list = iPage.getRecords();
        if (list == null || list.isEmpty()) {
            return PageResult.empty();
        }

        List<EmployeeVO> vos = toVoList(list);

        PageResult<EmployeeVO> result = new PageResult<>();
        result.setRecords(vos);
        result.setTotal(iPage.getTotal());
        result.setPageNum(iPage.getCurrent());
        result.setPageSize(iPage.getSize());
        result.setPages(iPage.getPages());
        return result;
    }

    @Override
    public List<EmployeeVO> listForExport(
            Long deptId, Integer status, String keyword, String roleCode) {
        LambdaQueryWrapper<Employee> wrapper = buildListWrapper(deptId, status, keyword, roleCode);
        wrapper.last("LIMIT " + (EXPORT_LIMIT + 1));
        List<Employee> list = employeeMapper.selectList(wrapper);
        if (list.size() > EXPORT_LIMIT) {
            throw new BusinessException("导出数据超过 " + EXPORT_LIMIT + " 条，请缩小范围后重试");
        }
        return toVoList(list);
    }

    private LambdaQueryWrapper<Employee> buildListWrapper(
            Long deptId, Integer status, String keyword, String roleCode) {
        LambdaQueryWrapper<Employee> wrapper = new LambdaQueryWrapper<>();
        if (SecurityUtil.hasRole("DEPT_MANAGER") && !SecurityUtil.isHrStaff()) {
            Long scopeDeptId = SecurityUtil.requireDeptId();
            wrapper.eq(Employee::getDeptId, scopeDeptId);
        } else if (SecurityUtil.hasRole("EMPLOYEE") && !SecurityUtil.isManagerUp()) {
            Long employeeId = SecurityUtil.requireEmployeeId();
            wrapper.eq(Employee::getId, employeeId);
        }
        if (deptId != null) {
            wrapper.eq(Employee::getDeptId, deptId);
        }
        if (status != null) {
            wrapper.eq(Employee::getStatus, status);
        }
        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(Employee::getName, kw)
                    .or().like(Employee::getEmpNo, kw)
                    .or().like(Employee::getPhone, kw));
        }
        if (StringUtils.hasText(roleCode)) {
            String code = roleCode.trim();
            wrapper.apply("""
                    EXISTS (
                      SELECT 1 FROM sys_user u
                      INNER JOIN sys_user_role ur ON u.id = ur.user_id
                      INNER JOIN sys_role r ON r.id = ur.role_id
                      WHERE u.employee_id = hr_employee.id
                        AND u.deleted = 0
                        AND r.deleted = 0
                        AND r.status = 1
                        AND r.role_code = {0}
                    )
                    """, code);
        }
        wrapper.orderByDesc(Employee::getCreatedAt);
        return wrapper;
    }

    private List<EmployeeVO> toVoList(List<Employee> list) {
        if (list == null || list.isEmpty()) {
            return List.of();
        }
        Set<Long> deptIds = list.stream()
                .map(Employee::getDeptId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<Long> positionIds = list.stream()
                .map(Employee::getPositionId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<Long> employeeIds = list.stream()
                .map(Employee::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        Map<Long, String> deptNameMap = deptIds.isEmpty()
                ? Map.of()
                : departmentMapper.selectBatchIds(deptIds).stream()
                        .collect(Collectors.toMap(Department::getId, Department::getDeptName));
        Map<Long, String> positionNameMap = positionIds.isEmpty()
                ? Map.of()
                : positionMapper.selectBatchIds(positionIds).stream()
                        .collect(Collectors.toMap(Position::getId, Position::getPositionName));
        Map<Long, String> roleCodeMap = loadPrimaryRoleCodeMap(employeeIds);
        Map<Long, String> usernameMap = loadUsernameMap(employeeIds);
        Set<Long> managerIds = list.stream()
                .map(Employee::getManagerEmployeeId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, String> managerNameMap = managerIds.isEmpty()
                ? Map.of()
                : employeeMapper.selectBatchIds(managerIds).stream()
                        .collect(Collectors.toMap(Employee::getId, Employee::getName, (a, b) -> a));

        return list.stream()
                .map(employee -> {
                    EmployeeVO vo = toVO(employee,
                            deptNameMap.get(employee.getDeptId()),
                            positionNameMap.get(employee.getPositionId()));
                    vo.setRoleCode(roleCodeMap.get(employee.getId()));
                    vo.setUsername(usernameMap.get(employee.getId()));
                    if (employee.getManagerEmployeeId() != null) {
                        vo.setManagerName(managerNameMap.get(employee.getManagerEmployeeId()));
                    }
                    return vo;
                })
                .collect(Collectors.toList());
    }

    private Map<Long, String> loadUsernameMap(Set<Long> employeeIds) {
        if (employeeIds == null || employeeIds.isEmpty()) {
            return Map.of();
        }
        return userMapper.selectList(
                        new LambdaQueryWrapper<User>().in(User::getEmployeeId, employeeIds))
                .stream()
                .filter(user -> user.getEmployeeId() != null && StringUtils.hasText(user.getUsername()))
                .collect(Collectors.toMap(User::getEmployeeId, User::getUsername, (a, b) -> a));
    }

    /** 每个员工取一个展示角色：HR_ADMIN > HR_ER > HR_COMP > HR_SSC > DEPT_MANAGER > EMPLOYEE */
    private Map<Long, String> loadPrimaryRoleCodeMap(Set<Long> employeeIds) {
        if (employeeIds == null || employeeIds.isEmpty()) {
            return Map.of();
        }
        List<User> users = userMapper.selectList(
                new LambdaQueryWrapper<User>().in(User::getEmployeeId, employeeIds));
        if (users.isEmpty()) {
            return Map.of();
        }
        Map<Long, Long> empToUserId = users.stream()
                .filter(u -> u.getEmployeeId() != null)
                .collect(Collectors.toMap(User::getEmployeeId, User::getId, (a, b) -> a));
        Set<Long> userIds = empToUserId.values().stream().collect(Collectors.toSet());
        if (userIds.isEmpty()) {
            return Map.of();
        }
        List<UserRole> userRoles = userRoleMapper.selectList(
                new LambdaQueryWrapper<UserRole>().in(UserRole::getUserId, userIds));
        if (userRoles.isEmpty()) {
            return Map.of();
        }
        Set<Long> roleIds = userRoles.stream()
                .map(UserRole::getRoleId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, String> roleIdToCode = roleIds.isEmpty()
                ? Map.of()
                : roleMapper.selectBatchIds(roleIds).stream()
                        .filter(r -> r.getStatus() != null && r.getStatus() == 1)
                        .collect(Collectors.toMap(Role::getId, Role::getRoleCode, (a, b) -> a));

        Map<Long, List<String>> userRoleCodes = new HashMap<>();
        for (UserRole ur : userRoles) {
            String code = roleIdToCode.get(ur.getRoleId());
            if (code == null) {
                continue;
            }
            userRoleCodes.computeIfAbsent(ur.getUserId(), k -> new ArrayList<>()).add(code);
        }

        Map<Long, String> result = new HashMap<>();
        empToUserId.forEach((empId, userId) -> {
            List<String> codes = userRoleCodes.getOrDefault(userId, List.of());
            result.put(empId, pickPrimaryRoleCode(codes));
        });
        return result;
    }

    private String pickPrimaryRoleCode(List<String> codes) {
        if (codes == null || codes.isEmpty()) {
            return null;
        }
        for (String preferred : ASSIGNABLE_ROLE_PRIORITY) {
            if (codes.contains(preferred)) {
                return preferred;
            }
        }
        return codes.get(0);
    }

    @Override
    public EmployeeVO findById(Long id) {
        if (id == null) {
            throw new BusinessException("编号不能为空");
        }

        Employee employee = employeeMapper.selectById(id);
        if (employee == null) {
            throw new BusinessException("该员工不存在");
        }
        employeeDataScope.assertCanView(id);

        if (employee.getDeptId() == null) {
            throw new BusinessException("员工未关联部门");
        }
        Department department = departmentMapper.selectById(employee.getDeptId());
        if (department == null) {
            throw new BusinessException("员工关联的部门不存在");
        }

        if (employee.getPositionId() == null) {
            throw new BusinessException("员工未关联岗位");
        }
        Position position = positionMapper.selectById(employee.getPositionId());
        if (position == null) {
            throw new BusinessException("员工关联的岗位不存在");
        }

        return toVOWithRole(employee, department.getDeptName(), position.getPositionName());
    }

    private EmployeeVO toVOWithRole(Employee employee, String deptName, String positionName) {
        EmployeeVO vo = toVO(employee, deptName, positionName);
        Map<Long, String> roleMap = loadPrimaryRoleCodeMap(Set.of(employee.getId()));
        vo.setRoleCode(roleMap.get(employee.getId()));
        vo.setUsername(loadUsernameMap(Set.of(employee.getId())).get(employee.getId()));
        if (employee.getManagerEmployeeId() != null) {
            Employee manager = employeeMapper.selectById(employee.getManagerEmployeeId());
            if (manager != null) {
                vo.setManagerName(manager.getName());
            }
        }
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void insert(EmployeeCreateDTO dto) {
        Department department = departmentMapper.selectById(dto.getDeptId());
        if (department == null) {
            throw new BusinessException("部门不存在");
        }
        Position position = positionMapper.selectById(dto.getPositionId());
        if (position == null) {
            throw new BusinessException("岗位不存在");
        }
        if (!position.getDeptId().equals(dto.getDeptId())) {
            throw new BusinessException("岗位不属于所选部门");
        }
        Long count = employeeMapper.selectCount(
                new LambdaQueryWrapper<Employee>().eq(Employee::getEmpNo, dto.getEmpNo())
        );
        if (count > 0) {
            throw new BusinessException("工号已存在");
        }
        String username = dto.getUsername().trim();
        Long userCount = userMapper.selectCount(
                new LambdaQueryWrapper<User>().eq(User::getUsername, username)
        );
        if (userCount > 0) {
            throw new BusinessException("该用户名已存在");
        }
        if (dto.getPassword() == null || dto.getPassword().isBlank()) {
            throw new BusinessException("密码不能为空");
        }
        assertManager(null, dto.getManagerEmployeeId());

        String roleCode = dto.getRoleCode() != null && !dto.getRoleCode().isBlank()
                ? dto.getRoleCode().trim()
                : positionRoleDictService.resolveRoleCode(dto.getPositionId());
        if (roleCode == null || roleCode.isBlank()) {
            roleCode = "EMPLOYEE";
        }
        if ("SUPER_ADMIN".equals(roleCode)) {
            throw new BusinessException("不允许通过员工开户创建超级管理员");
        }
        Role role = roleMapper.selectOne(
                new LambdaQueryWrapper<Role>()
                        .eq(Role::getRoleCode, roleCode)
                        .eq(Role::getStatus, 1)
        );
        if (role == null) {
            throw new BusinessException("角色不存在或已禁用");
        }

        Employee employee = toEntity(dto);
        employeeMapper.insert(employee);

        User user = new User();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setEmployeeId(employee.getId());
        user.setStatus(1);
        userMapper.insert(user);

        UserRole userRole = new UserRole();
        userRole.setUserId(user.getId());
        userRole.setRoleId(role.getId());
        userRoleMapper.insert(userRole);
        try {
            checklistService.startForEmployee(employee.getId(), "ONBOARD", "EMPLOYEE", employee.getId());
        } catch (Exception e) {
            log.warn("入职清单启动失败 empId={}: {}", employee.getId(), e.getMessage());
        }
        try {
            leaveService.initBalancesForEmployee(employee.getId(), LocalDate.now().getYear());
        } catch (Exception e) {
            log.warn("假期额度初始化失败 empId={}: {}", employee.getId(), e.getMessage());
        }
        log.info("员工入职成功: empNo={}, name={}, role={}", dto.getEmpNo(), dto.getName(), roleCode);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, EmployeeUpdateDTO dto) {
        if (id == null) {
            throw new BusinessException("编号不能为空");
        }
        Employee employee = employeeMapper.selectById(id);
        if (employee == null) {
            throw new BusinessException("员工不存在");
        }
        employeeDataScope.assertCanManage(id);
        Long deptId = dto.getDeptId() != null ? dto.getDeptId() : employee.getDeptId();
        Long positionId = dto.getPositionId() != null ? dto.getPositionId() : employee.getPositionId();
        if (dto.getDeptId() != null) {
            Department department = departmentMapper.selectById(dto.getDeptId());
            if (department == null) {
                throw new BusinessException("部门不存在");
            }
        }
        if (dto.getPositionId() != null) {
            Position position = positionMapper.selectById(dto.getPositionId());
            if (position == null) {
                throw new BusinessException("岗位不存在");
            }
        }
        if (dto.getDeptId() != null || dto.getPositionId() != null) {
            Position position = positionMapper.selectById(positionId);
            if (position == null) {
                throw new BusinessException("岗位不存在");
            }
            if (!position.getDeptId().equals(deptId)) {
                throw new BusinessException("岗位不属于所选部门");
            }
        }

        if (dto.getName() != null) employee.setName(dto.getName());
        if (dto.getDeptId() != null) employee.setDeptId(dto.getDeptId());
        if (dto.getPositionId() != null) employee.setPositionId(dto.getPositionId());
        assertManager(id, dto.getManagerEmployeeId());
        employee.setManagerEmployeeId(dto.getManagerEmployeeId());
        if (dto.getGender() != null) employee.setGender(dto.getGender());
        if (dto.getEmploymentType() != null) employee.setEmploymentType(dto.getEmploymentType());
        if (dto.getStatus() != null) {
            employee.setStatus(dto.getStatus());
            if (dto.getStatus() == 3) {
                userMapper.update(null, new LambdaUpdateWrapper<User>()
                        .eq(User::getEmployeeId, id)
                        .set(User::getStatus, 0));
            } else {
                userMapper.update(null, new LambdaUpdateWrapper<User>()
                        .eq(User::getEmployeeId, id)
                        .set(User::getStatus, 1));
            }
        }
        if (dto.getPhone() != null) employee.setPhone(dto.getPhone());
        if (dto.getEmail() != null) employee.setEmail(dto.getEmail());
        if (dto.getIdCard() != null) employee.setIdCard(dto.getIdCard());
        if (dto.getAvatar() != null) employee.setAvatar(dto.getAvatar());
        if (dto.getRemark() != null) employee.setRemark(dto.getRemark());
        if (dto.getSeniorityAdjustYears() != null) {
            if (!SecurityUtil.isHrComp()) {
                throw new BusinessException("仅薪酬专员或超级管理员可调整认可工龄");
            }
            employee.setSeniorityAdjustYears(dto.getSeniorityAdjustYears());
        }
        employeeMapper.updateById(employee);
        employeeMapper.update(null, new LambdaUpdateWrapper<Employee>()
                .eq(Employee::getId, id)
                .set(Employee::getManagerEmployeeId, dto.getManagerEmployeeId()));

        if (dto.getPassword() != null && !dto.getPassword().isBlank()) {
            if (!SecurityUtil.isSuperAdmin()) {
                throw new BusinessException("仅超级管理员可修改员工登录密码");
            }
            User user = userMapper.selectOne(
                    new LambdaQueryWrapper<User>().eq(User::getEmployeeId, id));
            if (user == null) {
                throw new BusinessException("该员工未关联登录账号，无法修改密码");
            }
            userMapper.update(null, new LambdaUpdateWrapper<User>()
                    .eq(User::getId, user.getId())
                    .set(User::getPassword, passwordEncoder.encode(dto.getPassword().trim())));
        }

        if (StringUtils.hasText(dto.getUsername())) {
            updateEmployeeUsername(id, employee.getEmpNo(), dto.getUsername());
        }

        if (dto.getRoleCode() != null && !dto.getRoleCode().isBlank()) {
            updateEmployeeRole(id, dto.getRoleCode().trim());
        }
    }

    private void updateEmployeeUsername(Long employeeId, String empNo, String rawUsername) {
        if (!SecurityUtil.isHrStaff()) {
            throw new BusinessException("仅人事或超级管理员可修改登录用户名");
        }
        String username = rawUsername.trim();
        if (username.isEmpty() || username.length() > 64 || username.chars().anyMatch(Character::isWhitespace)) {
            throw new BusinessException("登录用户名不能包含空格，长度须在1-64之间");
        }
        if (username.equals(empNo)) {
            throw new BusinessException("登录用户名不能与工号相同");
        }
        User user = userMapper.selectOne(
                new LambdaQueryWrapper<User>().eq(User::getEmployeeId, employeeId));
        if (user == null) {
            throw new BusinessException("该员工未关联登录账号，无法修改登录名");
        }
        if (username.equals(user.getUsername())) {
            return;
        }
        Long duplicated = userMapper.selectCount(
                new LambdaQueryWrapper<User>()
                        .eq(User::getUsername, username)
                        .ne(User::getId, user.getId()));
        if (duplicated != null && duplicated > 0) {
            throw new BusinessException("该用户名已存在");
        }
        userMapper.update(null, new LambdaUpdateWrapper<User>()
                .eq(User::getId, user.getId())
                .set(User::getUsername, username));
    }

    private void updateEmployeeRole(Long employeeId, String roleCode) {
        if (!SecurityUtil.isHrStaff()) {
            throw new BusinessException("仅 HR 职能角色或超级管理员可修改员工系统角色");
        }
        replaceAssignableRole(employeeId, roleCode);
    }

    @Override
    public void replaceAssignableRole(Long employeeId, String roleCode) {
        if (employeeId == null || !StringUtils.hasText(roleCode)) {
            return;
        }
        String code = roleCode.trim();
        if ("SUPER_ADMIN".equals(code)) {
            throw new BusinessException("不允许将员工角色设置为超级管理员");
        }
        if (!ASSIGNABLE_ROLE_PRIORITY.contains(code)) {
            throw new BusinessException("不支持的角色编码");
        }
        User user = userMapper.selectOne(
                new LambdaQueryWrapper<User>().eq(User::getEmployeeId, employeeId));
        if (user == null) {
            throw new BusinessException("该员工未关联登录账号，无法修改角色");
        }
        List<UserRole> existing = userRoleMapper.selectList(
                new LambdaQueryWrapper<UserRole>().eq(UserRole::getUserId, user.getId()));
        if (!existing.isEmpty()) {
            Set<Long> roleIds = existing.stream()
                    .map(UserRole::getRoleId)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());
            if (!roleIds.isEmpty()) {
                boolean isSuper = roleMapper.selectBatchIds(roleIds).stream()
                        .anyMatch(r -> "SUPER_ADMIN".equals(r.getRoleCode()));
                if (isSuper) {
                    log.info("跳过角色同步：员工账号含 SUPER_ADMIN, employeeId={}", employeeId);
                    return;
                }
            }
        }
        Role role = roleMapper.selectOne(
                new LambdaQueryWrapper<Role>()
                        .eq(Role::getRoleCode, code)
                        .eq(Role::getStatus, 1));
        if (role == null) {
            throw new BusinessException("角色不存在或已禁用");
        }
        userRoleMapper.delete(
                new LambdaQueryWrapper<UserRole>().eq(UserRole::getUserId, user.getId()));
        UserRole userRole = new UserRole();
        userRole.setUserId(user.getId());
        userRole.setRoleId(role.getId());
        userRoleMapper.insert(userRole);
        log.info("员工角色已更新: employeeId={}, role={}", employeeId, code);
    }

    @Override
    public void writeImportTemplate(HttpServletResponse response) {
        EmployeeImportRow sample = new EmployeeImportRow();
        sample.setEmpNo("E1001");
        sample.setName("张三");
        sample.setUsername("zhangsan");
        sample.setPassword(DEFAULT_IMPORT_PASSWORD);
        sample.setDeptCode("TECH");
        sample.setPositionCode("DEV_JR");
        sample.setGender("男");
        sample.setPhone("13800000000");
        sample.setEmail("zhangsan@example.com");
        sample.setHireDate("2026-01-01");
        sample.setRoleCode("");
        ExcelExportHelper.write(
                response, "员工导入模板.xlsx", "员工导入", EmployeeImportRow.class, List.of(sample));
    }

    @Override
    public EmployeeImportResultVO importEmployees(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("请上传 Excel 文件");
        }
        List<EmployeeImportRow> rows;
        try {
            rows = EasyExcel.read(file.getInputStream())
                    .head(EmployeeImportRow.class)
                    .sheet()
                    .doReadSync();
        } catch (Exception e) {
            throw new BusinessException("解析 Excel 失败：" + e.getMessage());
        }
        if (rows == null || rows.isEmpty()) {
            throw new BusinessException("Excel 中没有有效数据");
        }

        EmployeeImportResultVO result = new EmployeeImportResultVO();
        int excelRow = 1; // 表头为第1行
        for (EmployeeImportRow row : rows) {
            excelRow++;
            if (isBlankRow(row)) {
                continue;
            }
            try {
                transactionTemplate.executeWithoutResult(status -> insertFromImportRow(row));
                result.setSuccessCount(result.getSuccessCount() + 1);
            } catch (BusinessException e) {
                result.setFailCount(result.getFailCount() + 1);
                result.getFailures().add(new EmployeeImportFailureVO(
                        excelRow, row.getEmpNo(), e.getMessage()));
            } catch (Exception e) {
                result.setFailCount(result.getFailCount() + 1);
                result.getFailures().add(new EmployeeImportFailureVO(
                        excelRow, row.getEmpNo(), e.getMessage() == null ? "导入失败" : e.getMessage()));
            }
        }
        return result;
    }

    private boolean isBlankRow(EmployeeImportRow row) {
        return !StringUtils.hasText(row.getEmpNo())
                && !StringUtils.hasText(row.getName())
                && !StringUtils.hasText(row.getUsername())
                && !StringUtils.hasText(row.getDeptCode())
                && !StringUtils.hasText(row.getPositionCode());
    }

    private void insertFromImportRow(EmployeeImportRow row) {
        if (!StringUtils.hasText(row.getEmpNo())) {
            throw new BusinessException("工号不能为空");
        }
        if (!StringUtils.hasText(row.getName())) {
            throw new BusinessException("姓名不能为空");
        }
        if (!StringUtils.hasText(row.getUsername())) {
            throw new BusinessException("用户名不能为空");
        }
        if (!StringUtils.hasText(row.getDeptCode())) {
            throw new BusinessException("部门编码不能为空");
        }
        if (!StringUtils.hasText(row.getPositionCode())) {
            throw new BusinessException("岗位编码不能为空");
        }
        if (!StringUtils.hasText(row.getHireDate())) {
            throw new BusinessException("入职日期不能为空");
        }

        Department department = departmentMapper.selectOne(
                new LambdaQueryWrapper<Department>()
                        .eq(Department::getDeptCode, row.getDeptCode().trim())
                        .last("LIMIT 1"));
        if (department == null) {
            throw new BusinessException("部门编码不存在：" + row.getDeptCode());
        }
        Position position = positionMapper.selectOne(
                new LambdaQueryWrapper<Position>()
                        .eq(Position::getPositionCode, row.getPositionCode().trim())
                        .last("LIMIT 1"));
        if (position == null) {
            throw new BusinessException("岗位编码不存在：" + row.getPositionCode());
        }
        if (!Objects.equals(position.getDeptId(), department.getId())) {
            throw new BusinessException("岗位不属于该部门");
        }

        LocalDate hireDate;
        try {
            hireDate = parseHireDate(row.getHireDate().trim());
        } catch (DateTimeParseException e) {
            throw new BusinessException("入职日期格式错误，请用 yyyy-MM-dd");
        }

        String roleCode = null;
        if (StringUtils.hasText(row.getRoleCode())) {
            roleCode = row.getRoleCode().trim();
        } else {
            roleCode = positionRoleDictService.resolveRoleCode(position.getId());
        }
        if (!StringUtils.hasText(roleCode)) {
            roleCode = "EMPLOYEE";
        }

        String password = StringUtils.hasText(row.getPassword())
                ? row.getPassword().trim()
                : DEFAULT_IMPORT_PASSWORD;

        EmployeeCreateDTO dto = new EmployeeCreateDTO();
        dto.setEmpNo(row.getEmpNo().trim());
        dto.setName(row.getName().trim());
        dto.setUsername(row.getUsername().trim());
        dto.setPassword(password);
        dto.setDeptId(department.getId());
        dto.setPositionId(position.getId());
        dto.setHireDate(hireDate);
        dto.setPhone(StringUtils.hasText(row.getPhone()) ? row.getPhone().trim() : null);
        dto.setEmail(StringUtils.hasText(row.getEmail()) ? row.getEmail().trim() : null);
        dto.setGender(parseGender(row.getGender()));
        dto.setStatus(1);
        dto.setEmploymentType(1);
        dto.setRoleCode(roleCode);
        insert(dto);
    }

    private LocalDate parseHireDate(String raw) {
        String v = raw.replace('/', '-').trim();
        try {
            return LocalDate.parse(v, DateTimeFormatter.ISO_LOCAL_DATE);
        } catch (DateTimeParseException e) {
            return LocalDate.parse(v, DateTimeFormatter.ofPattern("yyyy-M-d"));
        }
    }

    private Integer parseGender(String gender) {
        if (!StringUtils.hasText(gender)) {
            return 1;
        }
        String g = gender.trim();
        if ("女".equals(g) || "2".equals(g)) {
            return 2;
        }
        return 1;
    }

    @Override
    public void delete(Long id) {
        if (id == null) {
            throw new BusinessException("编号不能为空");
        }
        Employee employee = employeeMapper.selectById(id);
        if (employee == null) {
            throw new BusinessException("员工不存在");
        }
        employeeDataScope.assertCanManage(id);
        Long userCount = userMapper.selectCount(
                new LambdaQueryWrapper<User>().eq(User::getEmployeeId, id)
        );
        if (userCount > 0) {
            throw new BusinessException("该员工已关联系统用户，无法删除");
        }
        employeeMapper.deleteById(id);
    }

    private void assertManager(Long employeeId, Long managerEmployeeId) {
        if (managerEmployeeId == null) {
            return;
        }
        if (employeeId != null && employeeId.equals(managerEmployeeId)) {
            throw new BusinessException("直属上级不能是员工本人");
        }
        Employee manager = employeeMapper.selectById(managerEmployeeId);
        if (manager == null) {
            throw new BusinessException("直属上级不存在");
        }
        Integer status = manager.getStatus();
        if (status != null && (status == 3 || status == 4)) {
            throw new BusinessException("直属上级须为在职或试用员工");
        }
    }

    private Employee toEntity(EmployeeCreateDTO dto) {
        Employee employee = new Employee();
        employee.setDeptId(dto.getDeptId());
        employee.setPositionId(dto.getPositionId());
        employee.setManagerEmployeeId(dto.getManagerEmployeeId());
        employee.setName(dto.getName());
        employee.setAvatar(dto.getAvatar());
        employee.setGender(dto.getGender() !=null ? dto.getGender() : 1);
        employee.setEmail(dto.getEmail());
        employee.setPhone(dto.getPhone());
        employee.setEmpNo(dto.getEmpNo());
        employee.setEmploymentType(dto.getEmploymentType() !=null ? dto.getEmploymentType() : 1);
        employee.setHireDate(dto.getHireDate());
        employee.setIdCard(dto.getIdCard());
        employee.setProbationEnd(dto.getProbationEnd());
        employee.setRemark(dto.getRemark());
        employee.setStatus(dto.getStatus() !=null ? dto.getStatus() : 1);
        return employee;
    }

    private EmployeeVO toVO(Employee employee,String deptName,String positionName) {
       EmployeeVO vo=new EmployeeVO();
       vo.setId(employee.getId());
       vo.setName(employee.getName());
       vo.setAvatar(avatarService.resolveEmployeeAvatarUrl(employee));
       vo.setEmail(employee.getEmail());
       vo.setPhone(employee.getPhone());
       vo.setGender(employee.getGender());
       vo.setDeptId(employee.getDeptId());
       vo.setPositionId(employee.getPositionId());
       vo.setManagerEmployeeId(employee.getManagerEmployeeId());
       vo.setHireDate(employee.getHireDate());
       vo.setSeniorityAdjustYears(
               employee.getSeniorityAdjustYears() == null ? 0 : employee.getSeniorityAdjustYears());
       java.time.LocalDate asOf = java.time.LocalDate.now();
       vo.setCompanySeniorityYears(
               SeniorityUtil.companyYears(employee.getHireDate(), asOf));
       vo.setEffectiveSeniorityYears(
               SeniorityUtil.effectiveYears(
                       employee.getHireDate(), employee.getSeniorityAdjustYears(), asOf));
       vo.setIdCard(employee.getIdCard());
       vo.setEmploymentType(employee.getEmploymentType());
       vo.setEmpNo(employee.getEmpNo());
       vo.setStatus(employee.getStatus());
       vo.setRemark(employee.getRemark());
       vo.setDeptName(deptName);
       vo.setPositionName(positionName);
       vo.setProbationEnd(employee.getProbationEnd());
       return vo;
    }
}
