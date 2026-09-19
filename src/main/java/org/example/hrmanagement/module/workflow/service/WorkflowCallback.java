package org.example.hrmanagement.module.workflow.service;

/** 业务在终审通过/驳回时的副作用钩子 */
public interface WorkflowCallback {
    String bizType();
    void onFinalApproved(Long bizId, String remark);
    void onRejected(Long bizId, String remark);
    /** 人事等需要生效日的业务；默认空实现 */
    default void onAutoEffect(Long bizId) {}
    default boolean needsEffectStep() { return false; }
}
