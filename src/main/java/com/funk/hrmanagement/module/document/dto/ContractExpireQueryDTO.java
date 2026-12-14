package com.funk.hrmanagement.module.document.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;
import com.funk.hrmanagement.common.dto.PageQuery;

@Data
@EqualsAndHashCode(callSuper = true)
public class ContractExpireQueryDTO extends PageQuery {

    private String status;

    private Integer withinDays;

    private Long deptId;

    private String keyword;
}