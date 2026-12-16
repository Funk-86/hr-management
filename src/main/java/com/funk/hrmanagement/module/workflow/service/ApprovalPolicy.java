package com.funk.hrmanagement.module.workflow.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.funk.hrmanagement.common.exception.BusinessException;
import com.funk.hrmanagement.common.security.LoginUser;
import com.funk.hrmanagement.common.util.SecurityUtil;
import com.funk.hrmanagement.module.workflow.constant.WfTaskStatus;
import com.funk.hrmanagement.module.workflow.entity.WfTask;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/** 待办列表、角标、业务按钮与实际执行使用同一套角色和节点约束。 */
@Component
public class ApprovalPolicy {
    private static final Set<String> HR_ROLES = Set.of("HR_SSC", "HR_COMP", "HR_ER");
    private static final Set<String> APPROVERS = Set.of("DEPT_MANAGER", "HR_ADMIN", "HR_SSC", "HR_COMP", "HR_ER", "SUPER_ADMIN");

    public static String personnelRole(Integer type) {
        return switch (type) {
            case 1, 3 -> "HR_ER";
            case 2 -> "HR_COMP";
            case 4 -> "HR_SSC";
            default -> throw new BusinessException("未知人事异动类型");
        };
    }

    public static boolean administers(String role) {
        return SecurityUtil.hasAnyRole("SUPER_ADMIN", "HR_ADMIN", role);
    }

    public static boolean canSeeSalary(Long employeeId) {
        return SecurityUtil.isHrComp() || (employeeId != null && employeeId.equals(SecurityUtil.getEmployeeId()));
    }

    private record Actor(Long user, Long employee, boolean supervisor, boolean admin, boolean manager,
                         List<String> hrRoles) {
        static Actor of(LoginUser login) {
            List<String> roles = login.getRoles() == null ? List.of() : login.getRoles();
            return new Actor(login.getUserId(), login.getEmployeeId(), roles.contains("SUPER_ADMIN"),
                    roles.contains("HR_ADMIN"), roles.stream().anyMatch(APPROVERS::contains),
                    roles.stream().filter(HR_ROLES::contains).toList());
        }

        boolean involved(WfTask task) {
            return (user != null && user.equals(task.getApplicantUserId()))
                    || (employee != null && (employee.equals(task.getApplicantEmpId())
                    || employee.equals(task.getSubjectEmpId())));
        }
    }

    public boolean canAct(WfTask task, LoginUser user) {
        if (user == null || task == null || task.getActivatedAt() == null
                || !Objects.equals(task.getStatus(), WfTaskStatus.PENDING)) return false;
        Actor actor = Actor.of(user);
        if (actor.involved(task)
                || (actor.user() != null && actor.user().equals(task.getPreviousUserId()))
                || (actor.employee() != null && actor.employee().equals(task.getPreviousEmpId()))) return false;
        if (actor.supervisor()) return true;
        if ("MANAGER".equals(task.getNodeCode())) {
            return actor.manager() && actor.employee() != null && actor.employee().equals(task.getAssigneeEmpId());
        }
        return "HR".equals(task.getNodeCode()) && (actor.admin()
                || (task.getAssigneeRole() != null && actor.hrRoles().contains(task.getAssigneeRole())));
    }

    public LambdaQueryWrapper<WfTask> pending(LoginUser user) {
        Actor actor = Actor.of(user);
        LambdaQueryWrapper<WfTask> q = new LambdaQueryWrapper<WfTask>()
                .eq(WfTask::getStatus, WfTaskStatus.PENDING).isNotNull(WfTask::getActivatedAt);
        if (actor.employee() != null) {
            q.and(x -> x.isNull(WfTask::getApplicantEmpId).or().ne(WfTask::getApplicantEmpId, actor.employee()))
             .and(x -> x.isNull(WfTask::getPreviousEmpId).or().ne(WfTask::getPreviousEmpId, actor.employee()))
             .and(x -> x.isNull(WfTask::getSubjectEmpId).or().ne(WfTask::getSubjectEmpId, actor.employee()));
        }
        q.and(x -> x.isNull(WfTask::getPreviousUserId).or().ne(WfTask::getPreviousUserId, actor.user()));
        q.and(x -> x.isNull(WfTask::getApplicantUserId).or().ne(WfTask::getApplicantUserId, actor.user()));
        if (actor.supervisor()) return q;
        if (!actor.manager()) return q.apply("1=0");
        return q.and(allowed -> {
            allowed.apply("1=0");
            if (actor.employee() != null) {
                allowed.or(x -> x.eq(WfTask::getNodeCode, "MANAGER").eq(WfTask::getAssigneeEmpId, actor.employee()));
            }
            if (actor.admin()) {
                allowed.or().eq(WfTask::getNodeCode, "HR");
            } else if (!actor.hrRoles().isEmpty()) {
                allowed.or(x -> x.eq(WfTask::getNodeCode, "HR").in(WfTask::getAssigneeRole, actor.hrRoles()));
            }
        });
    }

    public LambdaQueryWrapper<WfTask> list(String scope, LoginUser user) {
        if ("pending".equals(scope) || "todo".equals(scope)) return pending(user);
        LambdaQueryWrapper<WfTask> q = new LambdaQueryWrapper<>();
        Long emp = user.getEmployeeId();
        if ("done".equals(scope)) {
            return q.in(WfTask::getStatus, WfTaskStatus.APPROVED, WfTaskStatus.REJECTED)
                    .and(x -> x.eq(WfTask::getActionUserId, user.getUserId())
                            .or(emp != null).eq(emp != null, WfTask::getActionEmpId, emp));
        }
        // 一个流程只显示一行。初审结束或跳过后，展示终审节点。
        q.and(x -> x.eq(WfTask::getNodeSeq, 1).in(WfTask::getStatus, 0, 2, 4)
                .or(y -> y.eq(WfTask::getNodeSeq, 2).apply("""
                        NOT EXISTS (SELECT 1 FROM wf_task first_node
                        WHERE first_node.biz_type=wf_task.biz_type AND first_node.biz_id=wf_task.biz_id
                          AND first_node.node_seq=1 AND first_node.status IN (0,2,4))
                        """)));
        switch (scope) {
            case "mine" -> q.and(x -> x.eq(WfTask::getApplicantUserId, user.getUserId())
                    .or(emp != null).eq(emp != null, WfTask::getApplicantEmpId, emp));
            case "cc" -> {
                if (emp == null) return q.apply("1=0");
                q.eq(WfTask::getSubjectEmpId, emp)
                        .and(x -> x.isNull(WfTask::getApplicantEmpId).or().ne(WfTask::getApplicantEmpId, emp))
                        .and(x -> x.isNull(WfTask::getApplicantUserId).or().ne(WfTask::getApplicantUserId, user.getUserId()));
            }
            case "all" -> {
                if (!SecurityUtil.isHrStaff()) throw new BusinessException("仅人事可以查看全部审批");
            }
            default -> throw new BusinessException("无效的审批列表类型");
        }
        return q;
    }

    public void checkView(List<WfTask> tasks, LoginUser login) {
        if (!SecurityUtil.isHrStaff() && !participates(tasks,login)) throw new BusinessException("无权查看此审批流程");
    }

    public boolean participates(List<WfTask> tasks, LoginUser login) {
        Actor actor = Actor.of(login);
        return tasks.stream().anyMatch(t -> actor.involved(t) || canAct(t, login)
                || (actor.employee() != null && actor.employee().equals(t.getActionEmpId()))
                || (actor.user() != null && actor.user().equals(t.getActionUserId())));
    }
}
