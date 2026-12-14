package com.funk.hrmanagement.module.recruit.vo;

import lombok.Data;
import java.time.LocalDateTime;

@Data
public class JobPostVO {
    private Long id;
    private String title;
    private String jdText;
    private Long positionId;
    private String positionName;
    private Long deptId;
    private String deptName;
    private String status;
    private LocalDateTime createdAt;
}
