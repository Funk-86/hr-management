package com.funk.hrmanagement.module.document.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.funk.hrmanagement.common.mail.MailService;
import com.funk.hrmanagement.module.auth.entity.Role;
import com.funk.hrmanagement.module.auth.entity.User;
import com.funk.hrmanagement.module.auth.entity.UserRole;
import com.funk.hrmanagement.module.auth.mapper.RoleMapper;
import com.funk.hrmanagement.module.auth.mapper.UserMapper;
import com.funk.hrmanagement.module.auth.mapper.UserRoleMapper;
import com.funk.hrmanagement.module.contract.entity.HrContract;
import com.funk.hrmanagement.module.contract.mapper.HrContractMapper;
import com.funk.hrmanagement.module.document.constant.DocumentType;
import com.funk.hrmanagement.module.document.entity.EmployeeDocument;
import com.funk.hrmanagement.module.document.mapper.EmployeeDocumentMapper;
import com.funk.hrmanagement.module.document.service.ContractExpireReminderService;
import com.funk.hrmanagement.module.employee.entity.Employee;
import com.funk.hrmanagement.module.employee.mapper.EmployeeMapper;
import com.funk.hrmanagement.module.notification.constant.NotificationBizType;
import com.funk.hrmanagement.module.notification.entity.Notification;
import com.funk.hrmanagement.module.notification.mapper.NotificationMapper;
import com.funk.hrmanagement.module.notification.service.NotificationService;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ContractExpireReminderServiceImpl implements ContractExpireReminderService {

    private static final int LOOKAHEAD_DAYS = 30;

    private final EmployeeDocumentMapper documentMapper;
    private final HrContractMapper hrContractMapper;
    private final EmployeeMapper employeeMapper;
    private final RoleMapper roleMapper;
    private final UserRoleMapper userRoleMapper;
    private final UserMapper userMapper;
    private final NotificationMapper notificationMapper;
    private final NotificationService notificationService;
    private final MailService mailService;

    @Override
    public int runReminder() {
        LocalDate today = LocalDate.now();
        LocalDate end = today.plusDays(LOOKAHEAD_DAYS);

        List<EmployeeDocument> docs = documentMapper.selectList(
                new LambdaQueryWrapper<EmployeeDocument>()
                        .eq(EmployeeDocument::getDocType, DocumentType.LABOR_CONTRACT)
                        .isNotNull(EmployeeDocument::getExpireDate)
                        .le(EmployeeDocument::getExpireDate, end)
                        .orderByAsc(EmployeeDocument::getExpireDate));

        List<HrContract> contracts = hrContractMapper.selectList(
                new LambdaQueryWrapper<HrContract>()
                        .eq(HrContract::getStatus, "ACTIVE")
                        .isNotNull(HrContract::getEndDate)
                        .le(HrContract::getEndDate, end)
                        .orderByAsc(HrContract::getEndDate));

        if (docs.isEmpty() && contracts.isEmpty()) {
            log.info("[合同到期] {} 天内无即将到期合同", LOOKAHEAD_DAYS);
            return 0;
        }

        Set<Long> empIds = new LinkedHashSet<>();
        docs.forEach(d -> empIds.add(d.getEmployeeId()));
        contracts.forEach(c -> empIds.add(c.getEmployeeId()));
        Map<Long, Employee> empMap = empIds.isEmpty()
                ? Map.of()
                : employeeMapper.selectBatchIds(empIds).stream()
                .collect(Collectors.toMap(Employee::getId, Function.identity(), (a, b) -> a));

        List<EmployeeDocument> dueDocs = docs.stream()
                .filter(d -> {
                    Employee emp = empMap.get(d.getEmployeeId());
                    return emp != null && isActiveForContractExpire(emp.getStatus());
                })
                .toList();
        List<HrContract> dueContracts = contracts.stream()
                .filter(c -> {
                    Employee emp = empMap.get(c.getEmployeeId());
                    return emp != null && isActiveForContractExpire(emp.getStatus());
                })
                .toList();

        if (dueDocs.isEmpty() && dueContracts.isEmpty()) {
            log.info("[合同到期] 过滤后无在职员工");
            return 0;
        }

        List<User> hrUsers = listHrUsers();
        Map<Long, String> hrEmailByUserId = resolveEmailsForUsers(hrUsers);
        int sent = 0;
        LocalDateTime dayStart = LocalDateTime.of(today, LocalTime.MIN);

        for (EmployeeDocument doc : dueDocs) {
            Employee emp = empMap.get(doc.getEmployeeId());
            if (emp == null) {
                continue;
            }
            long daysLeft = ChronoUnit.DAYS.between(today, doc.getExpireDate());
            boolean expired = daysLeft < 0;
            String titleText = StringUtils.hasText(doc.getTitle()) ? doc.getTitle() : "labor-contract";
            String hrTitle = "合同到期提醒：" + emp.getName();
            String hrContent = expired
                    ? String.format("员工 %s（工号 %s）劳动合同《%s》已于 %s 过期（已过 %d 天），请尽快处理。",
                    emp.getName(), emp.getEmpNo(), titleText, doc.getExpireDate(), Math.abs(daysLeft))
                    : String.format("员工 %s（工号 %s）劳动合同《%s》将于 %s 到期，剩余 %d 天，请及时办理续签。",
                    emp.getName(), emp.getEmpNo(), titleText, doc.getExpireDate(), daysLeft);

            for (User hrUser : hrUsers) {
                if (alreadyNotifiedToday(hrUser.getId(), doc.getId(), dayStart)) {
                    continue;
                }
                notificationService.sendToUsers(
                        List.of(hrUser.getId()),
                        hrTitle,
                        hrContent,
                        NotificationBizType.CONTRACT_EXPIRE_REMIND,
                        doc.getId(),
                        NotificationBizType.DEFAULT_CONTRACT_EXPIRE_LINK);
                sent++;
                sendMailQuietly(hrEmailByUserId.get(hrUser.getId()), hrTitle, hrContent);
            }

            User selfUser = userMapper.selectOne(
                    new LambdaQueryWrapper<User>()
                            .eq(User::getEmployeeId, emp.getId())
                            .eq(User::getStatus, 1)
                            .last("LIMIT 1"));
            if (selfUser != null && !alreadyNotifiedToday(selfUser.getId(), doc.getId(), dayStart)) {
                String selfTitle = expired ? "您的劳动合同已过期" : "您的劳动合同即将到期";
                String selfContent = expired
                        ? String.format("您的劳动合同《%s》已于 %s 过期（已过 %d 天），请关注续签安排。",
                        titleText, doc.getExpireDate(), Math.abs(daysLeft))
                        : String.format("您的劳动合同《%s》将于 %s 到期（剩余 %d 天），请关注续签安排。",
                        titleText, doc.getExpireDate(), daysLeft);
                notificationService.sendToUsers(
                        List.of(selfUser.getId()),
                        selfTitle,
                        selfContent,
                        NotificationBizType.CONTRACT_EXPIRE_REMIND,
                        doc.getId(),
                        NotificationBizType.DEFAULT_DOCUMENT_LINK);
                sent++;
                sendMailQuietly(emp.getEmail(), selfTitle, selfContent);
            }
        }

        for (HrContract contract : dueContracts) {
            Employee emp = empMap.get(contract.getEmployeeId());
            if (emp == null) {
                continue;
            }
            long daysLeft = ChronoUnit.DAYS.between(today, contract.getEndDate());
            boolean expired = daysLeft < 0;
            String no = StringUtils.hasText(contract.getContractNo()) ? contract.getContractNo() : String.valueOf(contract.getId());
            // 与文档 id 区分，避免通知去重碰撞
            Long notifyBizId = -contract.getId();
            String hrTitle = "合同主数据到期：" + emp.getName();
            String hrContent = expired
                    ? String.format("员工 %s（工号 %s）合同主数据 %s 已于 %s 过期（已过 %d 天），请尽快处理。",
                    emp.getName(), emp.getEmpNo(), no, contract.getEndDate(), Math.abs(daysLeft))
                    : String.format("员工 %s（工号 %s）合同主数据 %s 将于 %s 到期，剩余 %d 天，请及时办理续签。",
                    emp.getName(), emp.getEmpNo(), no, contract.getEndDate(), daysLeft);
            for (User hrUser : hrUsers) {
                if (alreadyNotifiedToday(hrUser.getId(), notifyBizId, dayStart)) {
                    continue;
                }
                notificationService.sendToUsers(
                        List.of(hrUser.getId()),
                        hrTitle,
                        hrContent,
                        NotificationBizType.CONTRACT_EXPIRE_REMIND,
                        notifyBizId,
                        "/hr/contract");
                sent++;
                sendMailQuietly(hrEmailByUserId.get(hrUser.getId()), hrTitle, hrContent);
            }
        }

        log.info("[合同到期提醒] 文档 {} 份 + 主数据 {} 份，新发送站内信 {} 条",
                dueDocs.size(), dueContracts.size(), sent);
        return sent;
    }

    /** 合同到期提醒：排除离职(3)、退休(4) */
    private static boolean isActiveForContractExpire(Integer status) {
        return status == null || (status != 3 && status != 4);
    }

    private List<User> listHrUsers() {
        List<Role> roles = roleMapper.selectList(
                new LambdaQueryWrapper<Role>()
                        .in(Role::getRoleCode, List.of(
                                "SUPER_ADMIN", "HR_ADMIN", "HR_SSC", "HR_COMP", "HR_ER"))
                        .eq(Role::getStatus, 1));
        if (roles.isEmpty()) {
            return List.of();
        }
        List<Long> roleIds = roles.stream().map(Role::getId).toList();
        List<UserRole> userRoles = userRoleMapper.selectList(
                new LambdaQueryWrapper<UserRole>().in(UserRole::getRoleId, roleIds));
        Set<Long> userIds = new LinkedHashSet<>();
        for (UserRole ur : userRoles) {
            if (ur.getUserId() != null) {
                userIds.add(ur.getUserId());
            }
        }
        if (userIds.isEmpty()) {
            return List.of();
        }
        return userMapper.selectList(
                new LambdaQueryWrapper<User>()
                        .in(User::getId, userIds)
                        .eq(User::getStatus, 1));
    }

    private Map<Long, String> resolveEmailsForUsers(List<User> users) {
        Set<Long> empIds = users.stream()
                .map(User::getEmployeeId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (empIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> emailByEmp = employeeMapper.selectBatchIds(empIds).stream()
                .filter(e -> StringUtils.hasText(e.getEmail()))
                .collect(Collectors.toMap(Employee::getId, Employee::getEmail, (a, b) -> a));
        return users.stream()
                .filter(u -> u.getEmployeeId() != null && emailByEmp.containsKey(u.getEmployeeId()))
                .collect(Collectors.toMap(User::getId, u -> emailByEmp.get(u.getEmployeeId()), (a, b) -> a));
    }

    private void sendMailQuietly(String to, String subject, String text) {
        if (!StringUtils.hasText(to)) {
            return;
        }
        try {
            mailService.sendText(to.trim(), subject, text);
        } catch (Exception e) {
            log.warn("[合同到期提醒] mail failed to={}, reason={}", to, e.getMessage());
        }
    }

    private boolean alreadyNotifiedToday(Long userId, Long documentId, LocalDateTime dayStart) {
        Long count = notificationMapper.selectCount(
                new LambdaQueryWrapper<Notification>()
                        .eq(Notification::getUserId, userId)
                        .eq(Notification::getBizType, NotificationBizType.CONTRACT_EXPIRE_REMIND)
                        .eq(Notification::getBizId, documentId)
                        .ge(Notification::getCreatedAt, dayStart));
        return count != null && count > 0;
    }
}
