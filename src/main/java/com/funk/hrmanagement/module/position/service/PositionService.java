package com.funk.hrmanagement.module.position.service;

import com.funk.hrmanagement.module.position.dto.PositionCreateDTO;
import com.funk.hrmanagement.module.position.dto.PositionUpdateDTO;
import com.funk.hrmanagement.module.position.vo.PositionVO;

import java.util.List;

public interface PositionService {
    List<PositionVO> listByDeptId(Long deptId);

    PositionVO getById(Long id);

    void insert(PositionCreateDTO dto);

    void update(Long id, PositionUpdateDTO dto);

    void delete(Long id);
}
