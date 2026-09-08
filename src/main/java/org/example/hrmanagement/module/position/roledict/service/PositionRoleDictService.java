package org.example.hrmanagement.module.position.roledict.service;

import org.example.hrmanagement.module.position.roledict.dto.PositionRoleDictSaveDTO;
import org.example.hrmanagement.module.position.roledict.vo.PositionRoleDictVO;

import java.util.List;
import java.util.Map;
import java.util.Set;

public interface PositionRoleDictService {

    List<PositionRoleDictVO> list();

    void save(PositionRoleDictSaveDTO dto);

    void update(Long id, PositionRoleDictSaveDTO dto);

    void delete(Long id);

    /**
     * 查询启用中的岗位角色；无配置或停用返回 null。
     */
    String resolveRoleCode(Long positionId);

    /** 批量解析启用中的岗位角色（无配置不入 map） */
    Map<Long, String> resolveRoleCodes(Set<Long> positionIds);
}
