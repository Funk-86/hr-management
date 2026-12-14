package com.funk.hrmanagement.module.recruit.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class JobPostUpdateDTO {
    @Size(max = 128, message = "职位名称过长")
    private String title;
    @Size(max = 8000, message = "职位说明过长")
    private String jdText;
    private Long positionId;
    private String status;
}
