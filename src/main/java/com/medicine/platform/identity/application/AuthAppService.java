package com.medicine.platform.identity.application;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Objects;

import com.medicine.platform.common.audit.AuditPort;
import com.medicine.platform.common.audit.OperationLog;
import com.medicine.platform.common.audit.OperationResult;
import com.medicine.platform.common.api.ErrorCode;
import com.medicine.platform.common.exception.BizException;
import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.common.security.JwtTokenProvider;
import com.medicine.platform.common.security.Role;
import com.medicine.platform.common.security.SessionRegistry;
import com.medicine.platform.identity.domain.User;
import com.medicine.platform.identity.domain.UserRepository;
import com.medicine.platform.identity.domain.UserStatus;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 认证应用服务：登录与当前用户查询。
 */
@Service
public class AuthAppService {

    private static final Logger log = LoggerFactory.getLogger(AuthAppService.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final AuditPort auditPort;
    private final SessionRegistry sessions;
    private final boolean demoResetEnabled;

    public AuthAppService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                          JwtTokenProvider jwtTokenProvider, AuditPort auditPort, SessionRegistry sessions,
                          @Value("${demo.password-reset-enabled:false}") boolean demoResetEnabled) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenProvider = jwtTokenProvider;
        this.auditPort = auditPort;
        this.sessions = sessions;
        this.demoResetEnabled = demoResetEnabled;
    }

    public void logout(CurrentUser currentUser) {
        sessions.revoke(currentUser);
    }

    public LoginResult login(String phone, String password) {
        User user = userRepository.findByPhone(phone)
                .orElseThrow(() -> new BizException(ErrorCode.UNAUTHORIZED));
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new BizException(ErrorCode.FORBIDDEN);
        }
        if (!passwordEncoder.matches(password, user.getPassword())) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        // 最近登录时间属于审计字段，不应因未执行 V1 迁移（列不存在）导致登录失败。
        try {
            userRepository.updateLastLoginAt(user.getId());
        } catch (RuntimeException ex) {
            log.warn("更新最近登录时间失败，用户 {} 仍继续登录；请确认已执行 V1 迁移：{}",
                    user.getId(), ex.getMessage());
            log.debug("updateLastLoginAt failed", ex);
        }
        String token = jwtTokenProvider.generateToken(user.getId(), user.getRole(), user.getName(), user.getVersion());
        auditPort.record(loginAudit(user));
        return new LoginResult(token, jwtTokenProvider.getExpiresInSeconds(), user);
    }

    private OperationLog loginAudit(User user) {
        return new OperationLog(null, null, user.getId(), user.getRole().name(),
                "LOGIN", "USER", user.getId(), OperationResult.SUCCESS, null, null, null,
                LocalDateTime.now());
    }

    public User me(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new BizException(ErrorCode.UNAUTHORIZED));
    }

    public boolean isDemoResetEnabled() {
        return demoResetEnabled;
    }

    /** 仅供演示库模拟找回密码，未验证手机号归属。 */
    @Transactional
    public void resetPasswordByPhone(String phone, String newPassword, String confirmPassword) {
        if (!demoResetEnabled) {
            throw new BizException(ErrorCode.FORBIDDEN);
        }
        if (!Objects.equals(newPassword, confirmPassword)) {
            throw new BizException(ErrorCode.BAD_REQUEST.getCode(), "两次输入的密码不一致");
        }
        User user = userRepository.findByPhone(phone.trim())
                .filter(account -> account.getRole() == Role.PATIENT && account.getStatus() == UserStatus.ACTIVE)
                .orElseThrow(this::resetUnavailable);
        if (userRepository.resetActivePatientPassword(user.getId(), passwordEncoder.encode(newPassword)) == 0) {
            throw resetUnavailable();
        }
        auditPort.record(new OperationLog(null, null, null, "SYSTEM",
                "PASSWORD_RESET", "USER", user.getId(), OperationResult.SUCCESS, null, null,
                Map.of("source", "DEMO_SELF_SERVICE"), LocalDateTime.now()));
    }

    private BizException resetUnavailable() {
        return new BizException(ErrorCode.FORBIDDEN.getCode(), "该手机号无法自助重置密码，请核对号码或联系管理员");
    }

    /**
     * 患者自助注册。角色与状态由服务端固定，不接受调用方传入。
     * 手机号唯一性由数据库唯一索引兜底，避免“先查后插”的并发窗口。
     */
    public User register(String phone, String password, String name) {
        User user = new User();
        user.setPhone(phone);
        user.setPassword(passwordEncoder.encode(password));
        user.setName(name);
        user.setRole(Role.PATIENT);
        user.setStatus(UserStatus.ACTIVE);
        try {
            userRepository.save(user);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.DUPLICATE_PHONE);
        }
        return user;
    }
}
