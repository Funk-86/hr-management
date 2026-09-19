package org.example.hrmanagement.module.workflow.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.example.hrmanagement.module.workflow.entity.WfTask;

@Mapper
public interface WfTaskMapper extends BaseMapper<WfTask> {
}
