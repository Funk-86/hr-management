package org.example.hrmanagement.module.holiday.service;
import org.example.hrmanagement.module.holiday.dto.HolidaySaveDTO;
import org.example.hrmanagement.module.holiday.entity.Holiday;
import java.util.List;
public interface HolidayService {
    List<Holiday> listByYear(Integer year);
    Long create(HolidaySaveDTO dto);
    void update(Long id, HolidaySaveDTO dto);
    void delete(Long id);
    boolean isOffDay(java.time.LocalDate date);
}
