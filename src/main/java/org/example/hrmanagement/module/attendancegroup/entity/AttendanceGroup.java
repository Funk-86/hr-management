package org.example.hrmanagement.module.attendancegroup.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("hr_attendance_group")
public class AttendanceGroup {
    @TableId(type = IdType.AUTO)
    private Long id;

    private String groupName;
    private Long defaultShiftId;
    private Long deptId;
    private Integer status;
    private String remark;

}
