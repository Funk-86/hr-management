package org.example.hrmanagement.module.attendancegroup.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("hr_work_shift")
public class WorkShift {
    @TableId(type = IdType.AUTO)
    private Long id;

    private String shiftName;
    private java.time.LocalTime startTime;
    private java.time.LocalTime endTime;
    private Integer status;
    private String remark;

}
