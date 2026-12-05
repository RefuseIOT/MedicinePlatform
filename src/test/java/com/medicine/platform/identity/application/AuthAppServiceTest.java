package com.medicine.platform.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.medicine.platform.common.security.JwtTokenProvider;
import com.medicine.platform.common.security.Role;
import com.medicine.platform.identity.domain.User;
import com.medicine.platform.identity.domain.UserRepository;
import com.medicine.platform.identity.domain.UserStatus;

/**
 * 登录应用服务测试：审计字段写入失败不应阻断登录。
 */
@ExtendWith(MockitoExtension.class)
class AuthAppServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private JwtTokenProvider jwtTokenProvider;

    private AuthAppService authAppService;

    @BeforeEach
    void setUp() {
        authAppService = new AuthAppService(userRepository, passwordEncoder, jwtTokenProvider);
    }

    @Test
    void loginStillSucceedsWhenLastLoginUpdateFails() {
        User user = doctor();
        when(userRepository.findByPhone("13800138002")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("123456", "hash")).thenReturn(true);
        doThrow(new IllegalStateException("Unknown column 'last_login_at'"))
                .when(userRepository).updateLastLoginAt(2L);
        when(jwtTokenProvider.generateToken(2L, Role.DOCTOR, "李医生")).thenReturn("token");
        when(jwtTokenProvider.getExpiresInSeconds()).thenReturn(7200);

        LoginResult result = authAppService.login("13800138002", "123456");

        assertThat(result.token()).isEqualTo("token");
        assertThat(result.expiresIn()).isEqualTo(7200);
        assertThat(result.user()).isSameAs(user);
        verify(userRepository).updateLastLoginAt(2L);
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
}
