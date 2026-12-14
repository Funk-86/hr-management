package com.funk.hrmanagement.module.system.service;

import com.funk.hrmanagement.common.dto.PageQuery;
import com.funk.hrmanagement.common.result.PageResult;
import com.funk.hrmanagement.module.system.vo.OperationLogVO;

import java.time.LocalDateTime;

public interface OperationLogService {

    PageResult<OperationLogVO> page(
            String module,
            Integer status,
            Long userId,
            LocalDateTime startTime,
            LocalDateTime endTime,
            PageQuery pageQuery);

    OperationLogVO getById(Long id);
}
