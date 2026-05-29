package com.fakenews.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fakenews.system.config.AuthProperties;
import com.fakenews.system.dto.AuthCaptchaResponse;
import com.fakenews.system.dto.AuthSessionResponse;
import com.fakenews.system.dto.CurrentUserResponse;
import com.fakenews.system.dto.LoginRequest;
import com.fakenews.system.dto.RegisterRequest;
import com.fakenews.system.entity.SysCaptchaEntity;
import com.fakenews.system.entity.SysLoginSessionEntity;
import com.fakenews.system.entity.SysRoleEntity;
import com.fakenews.system.entity.SysUserEntity;
import com.fakenews.system.entity.SysUserRoleEntity;
import com.fakenews.system.error.ApiStatusException;
import com.fakenews.system.mapper.SysCaptchaMapper;
import com.fakenews.system.mapper.SysLoginSessionMapper;
import com.fakenews.system.mapper.SysRoleMapper;
import com.fakenews.system.mapper.SysUserMapper;
import com.fakenews.system.mapper.SysUserRoleMapper;
import com.fakenews.system.service.AuthService;
import com.fakenews.system.service.OperationLogService;
import com.fakenews.system.support.CaptchaImageGenerator;
import com.fakenews.system.support.ClientRequestSupport;
import com.fakenews.system.support.CurrentUserHolder;
import com.fakenews.system.support.JwtTokenSupport;
import com.fakenews.system.support.MapperQuerySupport;
import com.fakenews.system.support.PersistenceCallbackSupport;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class AuthServiceImpl implements AuthService {

    private static final String ROLE_USER = "USER";
    private static final Set<String> SUPPORTED_SCENES = Set.of("LOGIN", "REGISTER");
    private static final String CAPTCHA_SOURCE = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";

    private final SysUserMapper sysUserMapper;
    private final SysRoleMapper sysRoleMapper;
    private final SysUserRoleMapper sysUserRoleMapper;
    private final SysCaptchaMapper sysCaptchaMapper;
    private final SysLoginSessionMapper sysLoginSessionMapper;
    private final PasswordEncoder passwordEncoder;
    private final CaptchaImageGenerator captchaImageGenerator;
    private final AuthProperties authProperties;
    private final JwtTokenSupport jwtTokenSupport;
    private final OperationLogService operationLogService;

    public AuthServiceImpl(
            SysUserMapper sysUserMapper,
            SysRoleMapper sysRoleMapper,
            SysUserRoleMapper sysUserRoleMapper,
            SysCaptchaMapper sysCaptchaMapper,
            SysLoginSessionMapper sysLoginSessionMapper,
            PasswordEncoder passwordEncoder,
            CaptchaImageGenerator captchaImageGenerator,
            AuthProperties authProperties,
            JwtTokenSupport jwtTokenSupport,
            OperationLogService operationLogService
    ) {
        this.sysUserMapper = sysUserMapper;
        this.sysRoleMapper = sysRoleMapper;
        this.sysUserRoleMapper = sysUserRoleMapper;
        this.sysCaptchaMapper = sysCaptchaMapper;
        this.sysLoginSessionMapper = sysLoginSessionMapper;
        this.passwordEncoder = passwordEncoder;
        this.captchaImageGenerator = captchaImageGenerator;
        this.authProperties = authProperties;
        this.jwtTokenSupport = jwtTokenSupport;
        this.operationLogService = operationLogService;
    }

    @Transactional
    public AuthCaptchaResponse createCaptcha(String scene, HttpServletRequest request) {
        String normalizedScene = normalizeScene(scene);
        String code = generateCaptchaCode();

        SysCaptchaEntity captcha = new SysCaptchaEntity();
        captcha.setCaptchaKey(UUID.randomUUID().toString().replace("-", ""));
        captcha.setCodeHash(passwordEncoder.encode(code.toLowerCase(Locale.ROOT)));
        captcha.setScene(normalizedScene);
        captcha.setClientIp(ClientRequestSupport.resolveClientIp(request));
        captcha.setExpireAt(LocalDateTime.now().plus(authProperties.getCaptchaTtl()));
        PersistenceCallbackSupport.insert(sysCaptchaMapper, captcha);

        operationLogService.logSuccess("CAPTCHA", "AUTH", normalizedScene, null);
        return new AuthCaptchaResponse(
                captcha.getCaptchaKey(),
                captchaImageGenerator.generateDataUrl(code),
                normalizedScene,
                captcha.getExpireAt()
        );
    }

    @Transactional
    public AuthSessionResponse register(RegisterRequest requestBody, HttpServletRequest request) {
        validatePasswordConfirmation(requestBody.password(), requestBody.confirmPassword());
        validateUsernameAvailable(requestBody.username());
        verifyCaptcha(requestBody.captchaKey(), requestBody.captchaCode(), "REGISTER");

        SysUserEntity user = new SysUserEntity();
        user.setUsername(normalizeUsername(requestBody.username()));
        user.setPasswordHash(passwordEncoder.encode(requestBody.password()));
        user.setRealName(normalizeOptional(requestBody.realName()));
        user.setStatus(1);
        PersistenceCallbackSupport.insert(sysUserMapper, user);

        assignRole(user.getId(), ROLE_USER);
        CreatedSession createdSession = createSessionResponse(user, request);
        logAsUser(createdSession.response(), createdSession.tokenId(), "REGISTER", user.getUsername());
        return createdSession.response();
    }

    @Transactional
    public AuthSessionResponse login(LoginRequest requestBody, HttpServletRequest request) {
        verifyCaptcha(requestBody.captchaKey(), requestBody.captchaCode(), "LOGIN");

        SysUserEntity user = findUserByUsername(normalizeUsername(requestBody.username()));
        if (user == null) {
            throw new ApiStatusException(HttpStatus.UNAUTHORIZED, "该用户不存在");
        }

        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new ApiStatusException(HttpStatus.UNAUTHORIZED, "密码错误");
        }

        if (!StringUtils.hasText(requestBody.password())
                || !passwordEncoder.matches(requestBody.password(), user.getPasswordHash())) {
            throw new ApiStatusException(HttpStatus.UNAUTHORIZED, "密码错误");
        }

        CreatedSession createdSession = createSessionResponse(user, request);
        logAsUser(createdSession.response(), createdSession.tokenId(), "LOGIN", user.getUsername());
        return createdSession.response();
    }

    @Transactional(readOnly = true)
    public CurrentUserResponse currentUser() {
        CurrentUserHolder.CurrentUser currentUser = CurrentUserHolder.get();
        if (currentUser == null) {
            throw new ApiStatusException(HttpStatus.UNAUTHORIZED, "请先登录");
        }
        return new CurrentUserResponse(
                currentUser.userId(),
                currentUser.username(),
                currentUser.realName(),
                StringUtils.hasText(currentUser.realName()) ? currentUser.realName() : currentUser.username(),
                currentUser.roleCodes(),
                currentUser.primaryRole()
        );
    }

    @Transactional
    public void logoutCurrentSession() {
        CurrentUserHolder.CurrentUser currentUser = CurrentUserHolder.get();
        if (currentUser == null || !StringUtils.hasText(currentUser.tokenId())) {
            throw new ApiStatusException(HttpStatus.UNAUTHORIZED, "请先登录");
        }

        SysLoginSessionEntity session = findSessionByTokenId(currentUser.tokenId());
        if (session != null) {
            session.setStatus("LOGOUT");
            session.setLogoutTime(LocalDateTime.now());
            PersistenceCallbackSupport.updateById(sysLoginSessionMapper, session);
        }
        operationLogService.logSuccess("LOGOUT", "AUTH", currentUser.username(), null);
    }

    @Transactional
    public CurrentUserHolder.CurrentUser authenticate(String token) {
        if (!StringUtils.hasText(token)) {
            return null;
        }

        JwtTokenSupport.JwtClaims claims = jwtTokenSupport.verify(token);
        SysLoginSessionEntity session = findSessionByTokenId(claims.tokenId());
        if (session == null) {
            throw new ApiStatusException(HttpStatus.UNAUTHORIZED, "登录会话无效");
        }

        if (!"ACTIVE".equalsIgnoreCase(session.getStatus())) {
            throw new ApiStatusException(HttpStatus.UNAUTHORIZED, "登录会话已失效");
        }

        if (session.getExpireAt() != null && session.getExpireAt().isBefore(LocalDateTime.now())) {
            session.setStatus("EXPIRED");
            PersistenceCallbackSupport.updateById(sysLoginSessionMapper, session);
            throw new ApiStatusException(HttpStatus.UNAUTHORIZED, "登录已过期，请重新登录");
        }

        if (claims.userId() != null && !claims.userId().equals(session.getUserId())) {
            throw new ApiStatusException(HttpStatus.UNAUTHORIZED, "登录凭证与会话不匹配");
        }

        SysUserEntity user = sysUserMapper.selectById(session.getUserId());
        if (user == null) {
            throw new ApiStatusException(HttpStatus.UNAUTHORIZED, "用户不存在");
        }

        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new ApiStatusException(HttpStatus.FORBIDDEN, "当前账号已被禁用");
        }

        List<String> roleCodes = findRoleCodes(user.getId());
        return new CurrentUserHolder.CurrentUser(
                user.getId(),
                user.getUsername(),
                user.getRealName(),
                session.getTokenId(),
                roleCodes,
                resolvePrimaryRole(roleCodes)
        );
    }

    private CreatedSession createSessionResponse(SysUserEntity user, HttpServletRequest request) {
        List<String> roleCodes = findRoleCodes(user.getId());
        String tokenId = UUID.randomUUID().toString().replace("-", "");
        LocalDateTime expireAt = LocalDateTime.now().plus(authProperties.getSessionTtl());

        SysLoginSessionEntity session = new SysLoginSessionEntity();
        session.setUserId(user.getId());
        session.setTokenId(tokenId);
        session.setLoginIp(ClientRequestSupport.resolveClientIp(request));
        session.setUserAgent(request == null ? null : request.getHeader("User-Agent"));
        session.setLoginTime(LocalDateTime.now());
        session.setExpireAt(expireAt);
        session.setStatus("ACTIVE");
        PersistenceCallbackSupport.insert(sysLoginSessionMapper, session);

        user.setLastLoginIp(session.getLoginIp());
        user.setLastLoginAt(session.getLoginTime());
        PersistenceCallbackSupport.updateById(sysUserMapper, user);

        String token = jwtTokenSupport.createToken(
                user.getId(),
                user.getUsername(),
                user.getRealName(),
                tokenId,
                roleCodes,
                resolvePrimaryRole(roleCodes),
                expireAt
        );

        AuthSessionResponse response = new AuthSessionResponse(
                token,
                session.getExpireAt(),
                new CurrentUserResponse(
                        user.getId(),
                        user.getUsername(),
                        user.getRealName(),
                        StringUtils.hasText(user.getRealName()) ? user.getRealName() : user.getUsername(),
                        roleCodes,
                        resolvePrimaryRole(roleCodes)
                )
        );
        return new CreatedSession(response, tokenId);
    }

    private void verifyCaptcha(String captchaKey, String captchaCode, String scene) {
        SysCaptchaEntity captcha = findCaptchaByKey(captchaKey);
        if (captcha == null) {
            throw new ApiStatusException(HttpStatus.BAD_REQUEST, "验证码错误");
        }

        if (!scene.equalsIgnoreCase(captcha.getScene())) {
            throw new ApiStatusException(HttpStatus.BAD_REQUEST, "验证码错误");
        }

        if (captcha.getUsedFlag() != null && captcha.getUsedFlag() == 1) {
            throw new ApiStatusException(HttpStatus.BAD_REQUEST, "验证码错误");
        }

        if (captcha.getExpireAt() != null && captcha.getExpireAt().isBefore(LocalDateTime.now())) {
            throw new ApiStatusException(HttpStatus.BAD_REQUEST, "验证码错误");
        }

        if (!passwordEncoder.matches(normalizeCaptchaCode(captchaCode), captcha.getCodeHash())) {
            throw new ApiStatusException(HttpStatus.BAD_REQUEST, "验证码错误");
        }

        captcha.setUsedFlag(1);
        PersistenceCallbackSupport.updateById(sysCaptchaMapper, captcha);
    }

    private void validatePasswordConfirmation(String password, String confirmPassword) {
        if (!StringUtils.hasText(password) || !password.equals(confirmPassword)) {
            throw new ApiStatusException(HttpStatus.BAD_REQUEST, "两次输入的密码不一致");
        }
    }

    private void validateUsernameAvailable(String username) {
        String normalizedUsername = normalizeUsername(username);
        if (!normalizedUsername.matches("[A-Za-z0-9_]{4,50}")) {
            throw new ApiStatusException(HttpStatus.BAD_REQUEST, "账号需为 4 到 50 位字母、数字或下划线");
        }
        if (MapperQuerySupport.exists(sysUserMapper, new QueryWrapper<SysUserEntity>().eq("username", normalizedUsername))) {
            throw new ApiStatusException(HttpStatus.CONFLICT, "该账号已存在，请更换账号或直接登录");
        }
    }

    private void assignRole(Long userId, String roleCode) {
        SysRoleEntity role = findRoleByCode(roleCode);
        if (role == null) {
            throw new IllegalStateException("角色尚未初始化：" + roleCode);
        }

        if (MapperQuerySupport.exists(
                sysUserRoleMapper,
                new QueryWrapper<SysUserRoleEntity>()
                        .eq("user_id", userId)
                        .eq("role_id", role.getId())
        )) {
            return;
        }

        SysUserRoleEntity userRole = new SysUserRoleEntity();
        userRole.setUserId(userId);
        userRole.setRoleId(role.getId());
        PersistenceCallbackSupport.insert(sysUserRoleMapper, userRole);
    }

    private List<String> findRoleCodes(Long userId) {
        LinkedHashSet<String> roles = new LinkedHashSet<>();
        List<SysUserRoleEntity> mappings = sysUserRoleMapper.selectList(
                new QueryWrapper<SysUserRoleEntity>().eq("user_id", userId)
        );
        for (SysUserRoleEntity mapping : mappings) {
            SysRoleEntity role = sysRoleMapper.selectById(mapping.getRoleId());
            if (role != null && StringUtils.hasText(role.getRoleCode())) {
                roles.add(role.getRoleCode());
            }
        }

        if (roles.isEmpty()) {
            roles.add(ROLE_USER);
        }
        return List.copyOf(roles);
    }

    private String resolvePrimaryRole(List<String> roleCodes) {
        return roleCodes.stream()
                .min(Comparator.comparingInt(this::rolePriority))
                .orElse("ANONYMOUS");
    }

    private int rolePriority(String roleCode) {
        return switch (roleCode) {
            case "SUPER_ADMIN" -> 0;
            case "ADMIN" -> 1;
            case "USER" -> 2;
            default -> 99;
        };
    }

    private String generateCaptchaCode() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        StringBuilder builder = new StringBuilder(4);
        for (int index = 0; index < 4; index++) {
            builder.append(CAPTCHA_SOURCE.charAt(random.nextInt(CAPTCHA_SOURCE.length())));
        }
        return builder.toString();
    }

    private String normalizeScene(String scene) {
        String normalizedScene = StringUtils.hasText(scene) ? scene.trim().toUpperCase(Locale.ROOT) : "LOGIN";
        if (!SUPPORTED_SCENES.contains(normalizedScene)) {
            throw new ApiStatusException(HttpStatus.BAD_REQUEST, "不支持的验证码场景");
        }
        return normalizedScene;
    }

    private String normalizeUsername(String username) {
        return username == null ? "" : username.trim();
    }

    private String normalizeOptional(String value) {
        String normalized = value == null ? null : value.trim();
        return StringUtils.hasText(normalized) ? normalized : null;
    }

    private String normalizeCaptchaCode(String captchaCode) {
        return captchaCode == null ? "" : captchaCode.trim().toLowerCase(Locale.ROOT);
    }

    private SysUserEntity findUserByUsername(String username) {
        return MapperQuerySupport.selectFirst(
                sysUserMapper,
                new QueryWrapper<SysUserEntity>().eq("username", username)
        );
    }

    private SysRoleEntity findRoleByCode(String roleCode) {
        return MapperQuerySupport.selectFirst(
                sysRoleMapper,
                new QueryWrapper<SysRoleEntity>().eq("role_code", roleCode)
        );
    }

    private SysCaptchaEntity findCaptchaByKey(String captchaKey) {
        return MapperQuerySupport.selectFirst(
                sysCaptchaMapper,
                new QueryWrapper<SysCaptchaEntity>().eq("captcha_key", captchaKey)
        );
    }

    private SysLoginSessionEntity findSessionByTokenId(String tokenId) {
        return MapperQuerySupport.selectFirst(
                sysLoginSessionMapper,
                new QueryWrapper<SysLoginSessionEntity>().eq("token_id", tokenId)
        );
    }

    private void logAsUser(AuthSessionResponse response, String tokenId, String operationName, String bizId) {
        CurrentUserResponse user = response.user();
        CurrentUserHolder.set(new CurrentUserHolder.CurrentUser(
                user.id(),
                user.username(),
                user.realName(),
                tokenId,
                user.roles(),
                user.primaryRole()
        ));
        try {
            operationLogService.logSuccess(operationName, "AUTH", bizId, null);
        } finally {
            CurrentUserHolder.clear();
        }
    }

    private record CreatedSession(AuthSessionResponse response, String tokenId) {
    }
}
