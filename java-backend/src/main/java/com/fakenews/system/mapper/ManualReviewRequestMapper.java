package com.fakenews.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fakenews.system.entity.ManualReviewRequestEntity;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface ManualReviewRequestMapper extends BaseMapper<ManualReviewRequestEntity> {
}
