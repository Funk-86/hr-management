package com.funk.hrmanagement.module.workflow.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.funk.hrmanagement.common.exception.BusinessException;
import com.funk.hrmanagement.module.workflow.entity.WfTask;
import com.funk.hrmanagement.module.workflow.mapper.WfTaskMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;

/** 生效日批处理按单据提交。失败时先完整回滚，再单独登记重试原因。 */
@Service
@Slf4j
public class WorkflowEffects {
    private final TransactionTemplate transaction;
    private final WfTaskMapper tasks;
    private final WorkflowNotifications notifications;

    public WorkflowEffects(PlatformTransactionManager manager, WfTaskMapper tasks, WorkflowNotifications notifications) {
        transaction = new TransactionTemplate(manager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.tasks = tasks;
        this.notifications = notifications;
    }

    public int execute(String type, Collection<Long> ids, Consumer<Long> apply) {
        int success = 0;
        for (Long id : ids) {
            try {
                Boolean applied = transaction.execute(tx -> {
                    List<WfTask> flow = tasks.lockFlow(type, id);
                    if (!flow.isEmpty()) {
                        WfTask last = flow.get(flow.size() - 1);
                        if (!"WAITING".equals(last.getEffectState()) && !"FAILED".equals(last.getEffectState())) return false;
                    }
                    apply.accept(id);
                    return true;
                });
                if (Boolean.TRUE.equals(applied)) success++;
            } catch (RuntimeException ex) {
                log.warn("自动生效失败 {} #{}", type, id, ex);
                try {
                    transaction.executeWithoutResult(tx -> recordFailure(type, id, ex));
                } catch (RuntimeException problem) {
                    log.error("登记生效失败时出错 {} #{}", type, id, problem);
                }
            }
        }
        return success;
    }

    private void recordFailure(String type, Long id, RuntimeException error) {
        List<WfTask> flow = tasks.lockFlow(type, id);
        if (flow.isEmpty()) return;
        WfTask task = flow.get(flow.size() - 1);
        String message = error instanceof BusinessException ? error.getMessage() : "业务更新失败，请联系管理员";
        int changed = tasks.update(null, new LambdaUpdateWrapper<WfTask>()
                .eq(WfTask::getId, task.getId()).in(WfTask::getEffectState, "WAITING", "FAILED")
                .set(WfTask::getEffectState, "FAILED").set(WfTask::getEffectAt, LocalDateTime.now())
                .set(WfTask::getEffectNote, message == null ? "请核对业务信息" : message.substring(0, Math.min(255, message.length()))));
        if (changed == 1 && task.getRouteVersion() > 0) notifications.alert(task, WorkflowNotifications.Event.FAILED);
    }
}
