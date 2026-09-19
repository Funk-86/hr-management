package org.example.hrmanagement.module.recruit.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class InviteCreateDTO {
    @NotNull
    private Long jobPostId;
    /** 过期小时数，默认 168 */
    private Integer expireHours;
}
