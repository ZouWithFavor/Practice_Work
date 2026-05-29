package com.fakenews.system.support;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

public final class MapperQuerySupport {

    private MapperQuerySupport() {
    }

    public static <T> T selectFirst(BaseMapper<T> mapper, QueryWrapper<T> queryWrapper) {
        queryWrapper.last("limit 1");
        return mapper.selectOne(queryWrapper);
    }

    public static <T> boolean exists(BaseMapper<T> mapper, QueryWrapper<T> queryWrapper) {
        return mapper.selectCount(queryWrapper) > 0;
    }
}
