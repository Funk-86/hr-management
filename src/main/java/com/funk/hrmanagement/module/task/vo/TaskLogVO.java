package com.funk.hrmanagement.module.task.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class TaskLogVO {

    /** 创建 / 接受 / 进度 / 完成 / 驳回 / 催办 / 关闭 */
    private String action;

    private String remark;

    private Long operatorId;

    private String operatorName;

    private LocalDateTime createdAt;
}
