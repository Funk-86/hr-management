package org.example.hrmanagement.common.security;

/**
 * Spring Security @PreAuthorize 表达式常量（含兼容角色 HR_ADMIN）。
 */
public final class RoleExpressions {

    private RoleExpressions() {
    }

    /** 任一 HR 职能角色或超管 */
    public static final String HR_STAFF =
            "hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_COMP','HR_ER')";

    /** 共享服务：组织/花名册/假勤配置/合同文档 */
    public static final String HR_SSC =
            "hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC')";

    /** 薪酬专员 */
    public static final String HR_COMP =
            "hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_COMP')";

    /** 员工关系 */
    public static final String HR_ER =
            "hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_ER')";

    /** 经理及以上（含全部 HR 职能） */
    public static final String MANAGER_UP =
            "hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_COMP','HR_ER','DEPT_MANAGER')";

    /** 登录业务用户（含员工） */
    public static final String ALL =
            "hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_COMP','HR_ER','DEPT_MANAGER','EMPLOYEE')";
}
