package com.funk.hrmanagement.module.task.service;

import com.funk.hrmanagement.common.dto.PageQuery;
import com.funk.hrmanagement.common.result.PageResult;
import com.funk.hrmanagement.module.task.dto.TaskHallAbandonDTO;
import com.funk.hrmanagement.module.task.dto.TaskHallCreateDTO;
import com.funk.hrmanagement.module.task.dto.TaskHallReclaimDTO;
import com.funk.hrmanagement.module.task.entity.Task;
import com.funk.hrmanagement.module.task.vo.TaskHallClaimResultVO;
import com.funk.hrmanagement.module.task.vo.TaskVO;

public interface TaskHallService {

    void publish(TaskHallCreateDTO dto);

    PageResult<TaskVO> listOpen(PageQuery page);

    TaskHallClaimResultVO claim(Long taskId);

    void abandon(Long taskId, TaskHallAbandonDTO dto);

    void reclaim(Long taskId, TaskHallReclaimDTO dto);

    /** 关闭大厅任务时按逾期策略处理未完成执行人 */
    void applyClosePolicy(Task task, Long operatorEmpId, String reason);
}
