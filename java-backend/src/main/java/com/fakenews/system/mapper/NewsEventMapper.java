package com.fakenews.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fakenews.system.entity.NewsEventEntity;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface NewsEventMapper extends BaseMapper<NewsEventEntity> {
}
