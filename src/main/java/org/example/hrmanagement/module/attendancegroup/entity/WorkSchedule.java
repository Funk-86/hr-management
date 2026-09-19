package org.example.hrmanagement.module.attendancegroup.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("hr_schedule")
public class WorkSchedule {
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long groupId;
    private java.time.LocalDate workDate;
    private String dayType;
    private Long shiftId;

}
