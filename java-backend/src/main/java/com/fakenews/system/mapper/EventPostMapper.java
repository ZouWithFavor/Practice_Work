package com.fakenews.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fakenews.system.entity.EventPostEntity;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface EventPostMapper extends BaseMapper<EventPostEntity> {
}
