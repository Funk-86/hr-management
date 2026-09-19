package org.example.hrmanagement.module.attendancegroup.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("hr_attendance_group_member")
public class AttendanceGroupMember {
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long groupId;
    private Long employeeId;

}
