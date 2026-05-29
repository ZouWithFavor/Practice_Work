package com.fakenews.system.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fakenews.system.config.AdminProperties;
import com.fakenews.system.entity.SysRoleEntity;
import com.fakenews.system.entity.SysUserEntity;
import com.fakenews.system.entity.SysUserRoleEntity;
import com.fakenews.system.mapper.SysRoleMapper;
import com.fakenews.system.mapper.SysUserMapper;
import com.fakenews.system.mapper.SysUserRoleMapper;
import com.fakenews.system.support.MapperQuerySupport;
import com.fakenews.system.support.PersistenceCallbackSupport;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class AdminBootstrapInitializer implements ApplicationRunner {

    private final AdminProperties adminProperties;
    private final SysUserMapper sysUserMapper;
    private final SysRoleMapper sysRoleMapper;
    private final SysUserRoleMapper sysUserRoleMapper;
    private final PasswordEncoder passwordEncoder;

    public AdminBootstrapInitializer(
            AdminProperties adminProperties,
            SysUserMapper sysUserMapper,
            SysRoleMapper sysRoleMapper,
            SysUserRoleMapper sysUserRoleMapper,
            PasswordEncoder passwordEncoder
    ) {
        this.adminProperties = adminProperties;
        this.sysUserMapper = sysUserMapper;
        this.sysRoleMapper = sysRoleMapper;
        this.sysUserRoleMapper = sysUserRoleMapper;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        AdminProperties.BootstrapAdmin bootstrapAdmin = adminProperties.getBootstrapAdmin();
        if (!bootstrapAdmin.isEnabled()) {
            return;
        }

        String username = normalize(bootstrapAdmin.getUsername());
        String password = bootstrapAdmin.getPassword();
        if (!StringUtils.hasText(username) || !StringUtils.hasText(password)) {
            return;
        }

        SysUserEntity adminUser = MapperQuerySupport.selectFirst(
                sysUserMapper,
                new QueryWrapper<SysUserEntity>().eq("username", username)
        );
        if (adminUser == null) {
            adminUser = new SysUserEntity();
        }
        boolean created = adminUser.getId() == null;
        if (created) {
            adminUser.setUsername(username);
            adminUser.setPasswordHash(passwordEncoder.encode(password));
            adminUser.setRealName(normalize(bootstrapAdmin.getRealName()));
            adminUser.setStatus(1);
            PersistenceCallbackSupport.insert(sysUserMapper, adminUser);
        }

        ensureRoleBinding(adminUser.getId(), ensureRole("USER", "User", "submit detection task and request manual review").getId());
        ensureRoleBinding(adminUser.getId(), ensureRole("ADMIN", "Admin", "manage users, review tasks, train model, switch model and view logs").getId());
    }

    private SysRoleEntity ensureRole(String roleCode, String roleName, String description) {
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
        return role;
    }

    private void ensureRoleBinding(Long userId, Long roleId) {
        boolean exists = MapperQuerySupport.exists(
                sysUserRoleMapper,
                new QueryWrapper<SysUserRoleEntity>()
                        .eq("user_id", userId)
                        .eq("role_id", roleId)
        );
        if (exists) {
            return;
        }

        SysUserRoleEntity mapping = new SysUserRoleEntity();
        mapping.setUserId(userId);
        mapping.setRoleId(roleId);
        mapping.setAssignedBy(userId);
        PersistenceCallbackSupport.insert(sysUserRoleMapper, mapping);
    }

    private String normalize(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim();
        return normalized.isEmpty() ? null : normalized;
    }
}
