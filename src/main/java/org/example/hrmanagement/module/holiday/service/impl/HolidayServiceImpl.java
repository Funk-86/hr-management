package org.example.hrmanagement.module.holiday.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.example.hrmanagement.common.exception.BusinessException;
import org.example.hrmanagement.module.holiday.dto.HolidaySaveDTO;
import org.example.hrmanagement.module.holiday.entity.Holiday;
import org.example.hrmanagement.module.holiday.mapper.HolidayMapper;
import org.example.hrmanagement.module.holiday.service.HolidayService;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class HolidayServiceImpl implements HolidayService {
    private final HolidayMapper holidayMapper;

    @Override
    public List<Holiday> listByYear(Integer year) {
        int y = year != null ? year : LocalDate.now().getYear();
        return holidayMapper.selectList(new LambdaQueryWrapper<Holiday>()
                .eq(Holiday::getYear, y).orderByAsc(Holiday::getHolidayDate));
    }

    @Override
    public Long create(HolidaySaveDTO dto) {
        Long c = holidayMapper.selectCount(new LambdaQueryWrapper<Holiday>()
                .eq(Holiday::getHolidayDate, dto.getHolidayDate()));
        if (c != null && c > 0) throw new BusinessException("该日期已存在");
        Holiday h = toEntity(dto);
        holidayMapper.insert(h);
        return h.getId();
    }

    @Override
    public void update(Long id, HolidaySaveDTO dto) {
        Holiday h = holidayMapper.selectById(id);
        if (h == null) throw new BusinessException("节假日不存在");
        Long c = holidayMapper.selectCount(new LambdaQueryWrapper<Holiday>()
                .eq(Holiday::getHolidayDate, dto.getHolidayDate()).ne(Holiday::getId, id));
        if (c != null && c > 0) throw new BusinessException("该日期已存在");
        h.setHolidayDate(dto.getHolidayDate());
        h.setName(dto.getName());
        h.setHolidayType(dto.getHolidayType());
        h.setYear(dto.getHolidayDate().getYear());
        h.setRemark(dto.getRemark());
        holidayMapper.updateById(h);
    }

    @Override
    public void delete(Long id) {
        holidayMapper.deleteById(id);
    }

    @Override
    public boolean isOffDay(LocalDate date) {
        Holiday h = holidayMapper.selectOne(new LambdaQueryWrapper<Holiday>()
                .eq(Holiday::getHolidayDate, date).last("LIMIT 1"));
        if (h != null) {
            return !"WORKDAY".equalsIgnoreCase(h.getHolidayType());
        }
        DayOfWeek d = date.getDayOfWeek();
        return d == DayOfWeek.SATURDAY || d == DayOfWeek.SUNDAY;
    }

    private Holiday toEntity(HolidaySaveDTO dto) {
        Holiday h = new Holiday();
        h.setHolidayDate(dto.getHolidayDate());
        h.setName(dto.getName());
        h.setHolidayType(dto.getHolidayType());
        h.setYear(dto.getHolidayDate().getYear());
        h.setRemark(dto.getRemark());
        return h;
    }
}
