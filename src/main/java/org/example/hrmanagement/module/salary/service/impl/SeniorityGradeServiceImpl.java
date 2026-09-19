package org.example.hrmanagement.module.salary.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.example.hrmanagement.common.exception.BusinessException;
import org.example.hrmanagement.module.salary.dto.SeniorityGradeSaveDTO;
import org.example.hrmanagement.module.salary.entity.SeniorityGrade;
import org.example.hrmanagement.module.salary.mapper.SeniorityGradeMapper;
import org.example.hrmanagement.module.salary.service.SeniorityGradeService;
import org.example.hrmanagement.module.salary.vo.SeniorityGradeVO;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

@Service
@RequiredArgsConstructor
public class SeniorityGradeServiceImpl implements SeniorityGradeService {

    private final SeniorityGradeMapper seniorityGradeMapper;

    @Override
    public List<SeniorityGradeVO> list() {
        return seniorityGradeMapper.selectList(
                new LambdaQueryWrapper<SeniorityGrade>().orderByAsc(SeniorityGrade::getMinYears)
        ).stream().map(this::toVo).toList();
    }

    @Override
    public Long create(SeniorityGradeSaveDTO dto) {
        validateRange(dto);
        SeniorityGrade g = new SeniorityGrade();
        BeanUtils.copyProperties(dto, g);
        if (g.getStatus() == null) {
            g.setStatus(1);
        }
        seniorityGradeMapper.insert(g);
        return g.getId();
    }

    @Override
    public void update(Long id, SeniorityGradeSaveDTO dto) {
        SeniorityGrade exist = seniorityGradeMapper.selectById(id);
        if (exist == null) {
            throw new BusinessException("工龄薪档不存在");
        }
        validateRange(dto);
        BeanUtils.copyProperties(dto, exist);
        exist.setId(id);
        seniorityGradeMapper.updateById(exist);
    }

    @Override
    public void delete(Long id) {
        seniorityGradeMapper.deleteById(id);
    }

    @Override
    public SeniorityGrade matchEnabled(int effectiveYears) {
        List<SeniorityGrade> list = seniorityGradeMapper.selectList(
                new LambdaQueryWrapper<SeniorityGrade>()
                        .eq(SeniorityGrade::getStatus, 1)
                        .orderByAsc(SeniorityGrade::getMinYears));
        for (SeniorityGrade g : list) {
            int min = g.getMinYears() == null ? 0 : g.getMinYears();
            int max = g.getMaxYears() == null ? Integer.MAX_VALUE : g.getMaxYears();
            if (effectiveYears >= min && effectiveYears < max) {
                return g;
            }
        }
        return null;
    }

    private void validateRange(SeniorityGradeSaveDTO dto) {
        if (dto.getMaxYears() <= dto.getMinYears()) {
            throw new BusinessException("工龄上限必须大于下限");
        }
        if (dto.getSalaryCoeff() == null || dto.getSalaryCoeff().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException("基本工资系数必须大于0");
        }
    }

    private SeniorityGradeVO toVo(SeniorityGrade g) {
        SeniorityGradeVO vo = new SeniorityGradeVO();
        BeanUtils.copyProperties(g, vo);
        return vo;
    }
}
