package com.fakenews.system.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fakenews.system.entity.SysRoleEntity;
import com.fakenews.system.mapper.SysRoleMapper;
import com.fakenews.system.support.MapperQuerySupport;
import com.fakenews.system.support.PersistenceCallbackSupport;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class SystemRoleInitializer implements ApplicationRunner {

    private final SysRoleMapper sysRoleMapper;

    public SystemRoleInitializer(SysRoleMapper sysRoleMapper) {
        this.sysRoleMapper = sysRoleMapper;
    }

    @Override
    public void run(ApplicationArguments args) {
        ensureRole("USER", "User", "submit detection task and request manual review");
        ensureRole("ADMIN", "Admin", "manage users, review tasks, train model, switch model and view logs");
        ensureRole("SUPER_ADMIN", "SuperAdmin", "full administration privileges");
    }

    private void ensureRole(String roleCode, String roleName, String description) {
        SysRoleEntity role = MapperQuerySupport.selectFirst(
                sysRoleMapper,
                new QueryWrapper<SysRoleEntity>().eq("role_code", roleCode)
        );
        if (role == null) {
            role = new SysRoleEntity();
        }
        role.setRoleCode(roleCode);
        role.setRoleName(roleName);
        role.setDescription(description);
        role.setStatus(1);
        if (role.getId() == null) {
            PersistenceCallbackSupport.insert(sysRoleMapper, role);
        } else {
            PersistenceCallbackSupport.updateById(sysRoleMapper, role);
        }
    }
}
