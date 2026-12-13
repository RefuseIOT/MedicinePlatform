package com.medicine.platform.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.medicine.platform.common.audit.AuditPort;
import com.medicine.platform.common.exception.BizException;
import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.common.security.JwtTokenProvider;
import com.medicine.platform.common.security.Role;
import com.medicine.platform.common.security.SessionRegistry;
import com.medicine.platform.identity.domain.User;
import com.medicine.platform.identity.domain.UserRepository;
import com.medicine.platform.identity.domain.UserStatus;

/**
 * 登录应用服务测试：审计字段写入失败不应阻断登录。
 */
@ExtendWith(MockitoExtension.class)
class AuthAppServiceTest {

    @Mock
    private SessionRegistry sessions;
    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private JwtTokenProvider jwtTokenProvider;
    @Mock
    private AuditPort auditPort;

    private AuthAppService authAppService;

    @BeforeEach
    void setUp() {
        authAppService = new AuthAppService(userRepository, passwordEncoder, jwtTokenProvider, auditPort, sessions, true);
    }

    @Test
    void loginStillSucceedsWhenLastLoginUpdateFails() {
        User user = doctor();
        user.setVersion(7);
        when(userRepository.findByPhone("13800138002")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("123456", "hash")).thenReturn(true);
        doThrow(new IllegalStateException("Unknown column 'last_login_at'"))
                .when(userRepository).updateLastLoginAt(2L);
        when(jwtTokenProvider.generateToken(2L, Role.DOCTOR, "李医生", 7)).thenReturn("token");
        when(jwtTokenProvider.getExpiresInSeconds()).thenReturn(7200);

        LoginResult result = authAppService.login("13800138002", "123456");

        assertThat(result.token()).isEqualTo("token");
        assertThat(result.expiresIn()).isEqualTo(7200);
        assertThat(result.user()).isSameAs(user);
        verify(userRepository).updateLastLoginAt(2L);
    }

    @Test
    void logoutRevokesOnlyThePresentedSession() {
        CurrentUser current = new CurrentUser(2L, Role.DOCTOR, "李医生", "session-id", 123456L, 7);
        authAppService.logout(current);
        verify(sessions).revoke(current);
        verifyNoInteractions(userRepository);
    }

    private User doctor() {
        User user = new User();
        user.setId(2L);
        user.setPhone("13800138002");
        user.setPassword("hash");
        user.setName("李医生");
        user.setRole(Role.DOCTOR);
        user.setStatus(UserStatus.ACTIVE);
        return user;
    }

    private User patient() {
        User user = new User();
        user.setId(1L);
        user.setPhone("13800138001");
        user.setPassword("hash");
        user.setName("张患者");
        user.setRole(Role.PATIENT);
        user.setStatus(UserStatus.ACTIVE);
        return user;
    }

    @Test
    void forgotPasswordUpdatesPatientPassword() {
        when(userRepository.findByPhone("13800138001")).thenReturn(Optional.of(patient()));
        when(passwordEncoder.encode("newpass123")).thenReturn("new-hash");
        when(userRepository.resetActivePatientPassword(1L, "new-hash")).thenReturn(1);

        authAppService.resetPasswordByPhone("13800138001", "newpass123", "newpass123");

        verify(userRepository).resetActivePatientPassword(1L, "new-hash");
        verify(auditPort).record(argThat(log -> log.operatorId() == null && "SYSTEM".equals(log.actorRole())
                && "PASSWORD_RESET".equals(log.action()) && log.targetId().equals(1L)
                && "DEMO_SELF_SERVICE".equals(log.detail().get("source"))));
    }

    @Test
    void resetIsUnavailableOutsideDemo() {
        var service = new AuthAppService(userRepository, passwordEncoder, jwtTokenProvider, auditPort, sessions, false);
        assertThat(service.isDemoResetEnabled()).isFalse();
        assertThatThrownBy(() -> service.resetPasswordByPhone("13800138001", "newpass123", "newpass123"))
                .isInstanceOf(BizException.class);
        verifyNoInteractions(userRepository, passwordEncoder, auditPort);
    }

    @Test
    void forgotPasswordRejectsMismatchedConfirmation() {
        assertThatThrownBy(() -> authAppService.resetPasswordByPhone("13800138001", "newpass123", "other123"))
                .isInstanceOf(BizException.class).hasMessage("两次输入的密码不一致");
        verifyNoInteractions(userRepository, passwordEncoder, auditPort);
    }

    @Test
    void unavailableAccountsHaveTheSameResponse() {
        User disabled = patient();
        disabled.setStatus(UserStatus.DISABLED);
        when(userRepository.findByPhone("13800138001")).thenReturn(Optional.of(disabled));
        when(userRepository.findByPhone("13800138002")).thenReturn(Optional.of(doctor()));
        for (String phone : new String[]{"13800138001", "13800138002", "13800138009"}) {
            assertThatThrownBy(() -> authAppService.resetPasswordByPhone(phone, "newpass123", "newpass123"))
                    .isInstanceOf(BizException.class)
                    .hasMessage("该手机号无法自助重置密码，请核对号码或联系管理员");
        }
        verifyNoInteractions(passwordEncoder, auditPort);
    }

    @Test
    void resetDoesNotReportSuccessWhenPatientWasDisabledDuringUpdate() {
        when(userRepository.findByPhone("13800138001")).thenReturn(Optional.of(patient()));
        when(passwordEncoder.encode("newpass123")).thenReturn("new-hash");
        assertThatThrownBy(() -> authAppService.resetPasswordByPhone("13800138001", "newpass123", "newpass123"))
                .isInstanceOf(BizException.class);
        verifyNoInteractions(auditPort);
    }

    @Test
    void registerCreatesPatientWithEncodedPassword() {
        when(passwordEncoder.encode("123456")).thenReturn("encoded");
        when(userRepository.save(org.mockito.ArgumentMatchers.any(User.class))).thenAnswer(invocation -> {
            User saved = invocation.getArgument(0);
            saved.setId(1007L);
            return 1007L;
        });

        User user = authAppService.register("13800130007", "123456", "张三");

        assertThat(user.getId()).isEqualTo(1007L);
        assertThat(user.getRole()).isEqualTo(Role.PATIENT);
        assertThat(user.getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(user.getPassword()).isEqualTo("encoded");
        assertThat(user.getPhone()).isEqualTo("13800130007");
        assertThat(user.getName()).isEqualTo("张三");
    }

    @Test
    void registerFailsWhenPhoneAlreadyExists() {
        when(passwordEncoder.encode("123456")).thenReturn("encoded");
        when(userRepository.save(org.mockito.ArgumentMatchers.any(User.class)))
                .thenThrow(new org.springframework.dao.DuplicateKeyException("uk_sys_user_phone"));

        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> authAppService.register("13800138001", "123456", "张三"))
                .isInstanceOf(com.medicine.platform.common.exception.BizException.class)
                .extracting(ex -> ((com.medicine.platform.common.exception.BizException) ex).getCode())
                .isEqualTo(40904);
    }
}
