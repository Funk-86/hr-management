package org.example.hrmanagement.module.recruit.vo;

import lombok.Data;
import java.time.LocalDateTime;

@Data
public class JobPostVO {
    private Long id;
    private String title;
    private String jdText;
    private String status;
    private LocalDateTime createdAt;
}
