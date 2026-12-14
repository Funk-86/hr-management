package com.funk.hrmanagement.module.position.roledict.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import com.funk.hrmanagement.common.exception.BusinessException;
import com.funk.hrmanagement.module.position.entity.Position;
import com.funk.hrmanagement.module.position.mapper.PositionMapper;
import com.funk.hrmanagement.module.position.roledict.dto.PositionRoleDictSaveDTO;
import com.funk.hrmanagement.module.position.roledict.entity.PositionRoleDict;
import com.funk.hrmanagement.module.position.mapper.PositionRoleDictMapper;
import com.funk.hrmanagement.module.position.roledict.service.PositionRoleDictService;
import com.funk.hrmanagement.module.position.roledict.vo.PositionRoleDictVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PositionRoleDictServiceImpl implements PositionRoleDictService {

    private static final Set<String> ASSIGNABLE = Set.of(
            "HR_ADMIN", "HR_SSC", "HR_COMP", "HR_ER", "INTERVIEWER", "DEPT_MANAGER", "EMPLOYEE");

    private final PositionRoleDictMapper positionRoleDictMapper;
    private final PositionMapper positionMapper;

    @Override
    public List<PositionRoleDictVO> list() {
        List<PositionRoleDict> list = positionRoleDictMapper.selectList(
                new LambdaQueryWrapper<PositionRoleDict>().orderByAsc(PositionRoleDict::getPositionId));
        if (list.isEmpty()) {
            return List.of();
        }
        Set<Long> positionIds = list.stream()
                .map(PositionRoleDict::getPositionId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, Position> posMap = positionIds.isEmpty()
                ? Map.of()
                : positionMapper.selectBatchIds(positionIds).stream()
                .collect(Collectors.toMap(Position::getId, p -> p, (a, b) -> a));
        return list.stream().map(d -> {
            PositionRoleDictVO vo = new PositionRoleDictVO();
            vo.setId(d.getId());
            vo.setPositionId(d.getPositionId());
            Position p = posMap.get(d.getPositionId());
            if (p != null) {
                vo.setPositionName(p.getPositionName());
                vo.setPositionCode(p.getPositionCode());
            }
            vo.setRoleCode(d.getRoleCode());
            vo.setStatus(d.getStatus());
            vo.setRemark(d.getRemark());
            return vo;
        }).toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void save(PositionRoleDictSaveDTO dto) {
        requirePosition(dto.getPositionId());
        String roleCode = normalizeRole(dto.getRoleCode());
        Long count = positionRoleDictMapper.selectCount(
                new LambdaQueryWrapper<PositionRoleDict>()
                        .eq(PositionRoleDict::getPositionId, dto.getPositionId()));
        if (count != null && count > 0) {
            throw new BusinessException("该岗位已配置角色，请直接修改");
        }
        PositionRoleDict entity = new PositionRoleDict();
        entity.setPositionId(dto.getPositionId());
        entity.setRoleCode(roleCode);
        entity.setStatus(dto.getStatus() == null ? 1 : dto.getStatus());
        entity.setRemark(dto.getRemark());
        positionRoleDictMapper.insert(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, PositionRoleDictSaveDTO dto) {
        PositionRoleDict existing = positionRoleDictMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException("岗位角色字典不存在");
        }
        requirePosition(dto.getPositionId());
        String roleCode = normalizeRole(dto.getRoleCode());
        Long count = positionRoleDictMapper.selectCount(
                new LambdaQueryWrapper<PositionRoleDict>()
                        .eq(PositionRoleDict::getPositionId, dto.getPositionId())
                        .ne(PositionRoleDict::getId, id));
        if (count != null && count > 0) {
            throw new BusinessException("该岗位已配置角色");
        }
        existing.setPositionId(dto.getPositionId());
        existing.setRoleCode(roleCode);
        existing.setStatus(dto.getStatus() == null ? 1 : dto.getStatus());
        existing.setRemark(dto.getRemark());
        positionRoleDictMapper.updateById(existing);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        if (positionRoleDictMapper.selectById(id) == null) {
            throw new BusinessException("岗位角色字典不存在");
        }
        positionRoleDictMapper.deleteById(id);
    }

    @Override
    public String resolveRoleCode(Long positionId) {
        if (positionId == null) {
            return null;
        }
        PositionRoleDict dict = positionRoleDictMapper.selectOne(
                new LambdaQueryWrapper<PositionRoleDict>()
                        .eq(PositionRoleDict::getPositionId, positionId)
                        .eq(PositionRoleDict::getStatus, 1)
                        .last("LIMIT 1"));
        return dict == null ? null : dict.getRoleCode();
    }

    @Override
    public Map<Long, String> resolveRoleCodes(Set<Long> positionIds) {
        if (positionIds == null || positionIds.isEmpty()) {
            return Map.of();
        }
        List<PositionRoleDict> list = positionRoleDictMapper.selectList(
                new LambdaQueryWrapper<PositionRoleDict>()
                        .in(PositionRoleDict::getPositionId, positionIds)
                        .eq(PositionRoleDict::getStatus, 1));
        Map<Long, String> map = new HashMap<>();
        for (PositionRoleDict d : list) {
            if (d.getPositionId() != null && StringUtils.hasText(d.getRoleCode())) {
                map.put(d.getPositionId(), d.getRoleCode());
            }
        }
        return map;
    }

    private void requirePosition(Long positionId) {
        if (positionMapper.selectById(positionId) == null) {
            throw new BusinessException("岗位不存在");
        }
    }

    private String normalizeRole(String roleCode) {
        if (!StringUtils.hasText(roleCode)) {
            throw new BusinessException("角色编码不能为空");
        }
        String code = roleCode.trim();
        if ("SUPER_ADMIN".equals(code)) {
            throw new BusinessException("不允许将岗位映射为超级管理员");
        }
        if (!ASSIGNABLE.contains(code)) {
            throw new BusinessException(
                    "角色编码仅支持 HR_ADMIN / HR_SSC / HR_COMP / HR_ER / INTERVIEWER / DEPT_MANAGER / EMPLOYEE");
        }
        return code;
    }
}
