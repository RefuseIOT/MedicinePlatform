package com.medicine.platform.admin.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.medicine.platform.catalog.domain.DoctorProfile;
import com.medicine.platform.catalog.domain.DoctorProfileRepository;
import com.medicine.platform.common.audit.AuditPort;
import com.medicine.platform.common.audit.OperationLog;
import com.medicine.platform.common.api.PageQuery;
import com.medicine.platform.common.api.PageResponse;
import com.medicine.platform.common.exception.BizException;
import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.common.security.Role;
import com.medicine.platform.identity.domain.User;
import com.medicine.platform.identity.domain.UserRepository;
import com.medicine.platform.identity.domain.UserStatus;

/**
 * 管理员账号维护应用服务测试（Mockito，不起 Spring）。
 */
@ExtendWith(MockitoExtension.class)
class UserAdminServiceTest {

    private static final CurrentUser ADMIN = new CurrentUser(1L, Role.ADMIN, "管理员");

    @Mock
    private UserRepository userRepository;
    @Mock
    private DoctorProfileRepository doctorProfileRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private AuditPort auditPort;

    private UserAdminService service;

    @BeforeEach
    void setUp() {
        service = new UserAdminService(userRepository, doctorProfileRepository, passwordEncoder,
                auditPort);
    }

    @Test
    void listUsersReturnsPage() {
        User user = user(2L, Role.DOCTOR);
        when(userRepository.count(null, null, null)).thenReturn(1L);
        when(userRepository.search(null, null, null, 10, 10)).thenReturn(List.of(user));

        PageResponse<User> result = service.listUsers(ADMIN, null, null, null, 2, 10);

        assertThat(result.total()).isEqualTo(1);
        assertThat(result.items()).containsExactly(user);
        assertThat(result.page()).isEqualTo(2);
        assertThat(result.size()).isEqualTo(10);
        verify(userRepository).search(null, null, null, 10, 10);
    }

    @Test
    void createDoctorWritesUserAndProfile() {
        when(passwordEncoder.encode("123456")).thenReturn("encrypted");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(9L);
            return 9L;
        });

        User user = service.createUser(ADMIN, "13800138009", "123456", "新医生", Role.DOCTOR,
                1L, "主任医师", "呼吸", new BigDecimal("49.00"), "简介", true);

        assertThat(user.getId()).isEqualTo(9L);
        assertThat(user.getRole()).isEqualTo(Role.DOCTOR);
        verify(userRepository).save(any(User.class));
        verify(doctorProfileRepository).insert(any(DoctorProfile.class));
        OperationLog audit = capturedAudit();
        assertThat(audit.action()).isEqualTo("USER_CREATE");
        assertThat(audit.targetId()).isEqualTo(9L);
        assertThat(audit.detail()).containsEntry("role", "DOCTOR");
    }

    @Test
    void createPharmacistDoesNotWriteProfile() {
        when(passwordEncoder.encode("123456")).thenReturn("encrypted");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(8L);
            return 8L;
        });

        User user = service.createUser(ADMIN, "13800138008", "123456", "新药师", Role.PHARMACIST,
                null, null, null, null, null, null);

        assertThat(user.getRole()).isEqualTo(Role.PHARMACIST);
        verify(userRepository).save(any(User.class));
        verify(doctorProfileRepository, never()).insert(any());
    }

    @Test
    void createPatientIsRejected() {
        BizException exception = catchThrowableOfType(() -> service.createUser(
                ADMIN, "13800138001", "123456", "患者", Role.PATIENT,
                null, null, null, null, null, null), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40002);
        verify(userRepository, never()).save(any());
    }

    @Test
    void createDoctorMissingFieldIsRejected() {
        BizException exception = catchThrowableOfType(() -> service.createUser(
                ADMIN, "13800138009", "123456", "新医生", Role.DOCTOR,
                null, "主任医师", "呼吸", new BigDecimal("49.00"), null, null), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40002);
        verify(userRepository, never()).save(any());
    }

    @Test
    void createDuplicatePhoneReturns40904() {
        when(passwordEncoder.encode(any())).thenReturn("encrypted");
        when(userRepository.save(any(User.class))).thenThrow(new DuplicateKeyException("dup"));

        BizException exception = catchThrowableOfType(() -> service.createUser(
                ADMIN, "13800138002", "123456", "重复", Role.PHARMACIST,
                null, null, null, null, null, null), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40904);
    }

    @Test
    void cannotDisableSelf() {
        BizException exception = catchThrowableOfType(
                () -> service.updateStatus(ADMIN, 1L, UserStatus.DISABLED), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40002);
        verify(userRepository, never()).updateStatus(anyLong(), any());
    }

    @Test
    void updateStatusUserNotFound() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        BizException exception = catchThrowableOfType(
                () -> service.updateStatus(ADMIN, 99L, UserStatus.DISABLED), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40401);
    }

    @Test
    void nonAdminIsForbidden() {
        CurrentUser doctor = new CurrentUser(2L, Role.DOCTOR, "医生");

        BizException exception = catchThrowableOfType(
                () -> service.listUsers(doctor, null, null, null, 1, 20), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40301);
        verify(userRepository, never()).search(any(), any(), any(), anyInt(), anyInt());
    }

    @Test
    void resetPasswordStoresBcryptDigest() {
        when(userRepository.findById(5L)).thenReturn(Optional.of(user(5L, Role.PATIENT)));
        when(passwordEncoder.encode("newpass123")).thenReturn("$2a$10$encoded");

        service.resetPassword(ADMIN, 5L, "newpass123");

        verify(passwordEncoder).encode("newpass123");
        verify(userRepository).updatePassword(5L, "$2a$10$encoded");
        OperationLog audit = capturedAudit();
        assertThat(audit.action()).isEqualTo("USER_RESET_PASSWORD");
        assertThat(audit.targetId()).isEqualTo(5L);
        assertThat(audit.detail()).isNull();
    }

    @Test
    void listUsersClampsNonPositivePageAndOversizedSize() {
        when(userRepository.count(null, null, null)).thenReturn(0L);
        when(userRepository.search(null, null, null, 0, PageQuery.MAX_SIZE)).thenReturn(List.of());

        PageResponse<User> result = service.listUsers(ADMIN, null, null, null, 0, 1000);

        assertThat(result.page()).isEqualTo(1);
        assertThat(result.size()).isEqualTo(PageQuery.MAX_SIZE);
        verify(userRepository).search(null, null, null, 0, PageQuery.MAX_SIZE);
    }

    @Test
    void updateStatusRecordsAudit() {
        when(userRepository.findById(5L)).thenReturn(Optional.of(user(5L, Role.PATIENT)));

        service.updateStatus(ADMIN, 5L, UserStatus.DISABLED);

        OperationLog audit = capturedAudit();
        assertThat(audit.action()).isEqualTo("USER_STATUS_CHANGE");
        assertThat(audit.targetId()).isEqualTo(5L);
        assertThat(audit.detail()).containsEntry("from", "ACTIVE")
                .containsEntry("to", "DISABLED");
    }

    @Test
    void createUserAuditMasksPhone() {
        when(passwordEncoder.encode(any())).thenReturn("encrypted");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(9L);
            return 9L;
        });

        service.createUser(ADMIN, "13800138009", "123456", "新药师", Role.PHARMACIST,
                null, null, null, null, null, null);

        OperationLog audit = capturedAudit();
        assertThat((String) audit.detail().get("phone")).isEqualTo("138****8009");
        assertThat((String) audit.detail().get("phone")).isNotEqualTo("13800138009");
    }

    @Test
    void resetPasswordAuditContainsNoPassword() {
        when(userRepository.findById(5L)).thenReturn(Optional.of(user(5L, Role.PATIENT)));
        when(passwordEncoder.encode("newpass123")).thenReturn("$2a$10$encoded");

        service.resetPassword(ADMIN, 5L, "newpass123");

        OperationLog audit = capturedAudit();
        assertThat(audit.detail()).isNull();
    }

    private User user(Long id, Role role) {
        User user = new User();
        user.setId(id);
        user.setPhone("13800138001");
        user.setName("用户");
        user.setRole(role);
        user.setStatus(UserStatus.ACTIVE);
        return user;
    }

    private OperationLog capturedAudit() {
        ArgumentCaptor<OperationLog> captor = ArgumentCaptor.forClass(OperationLog.class);
        verify(auditPort).record(captor.capture());
        return captor.getValue();
    }
}
