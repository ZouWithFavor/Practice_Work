package com.fakenews.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fakenews.system.entity.SysUserEntity;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface SysUserMapper extends BaseMapper<SysUserEntity> {
}
