package com.medicine.platform.admin.application;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import com.medicine.platform.catalog.domain.DoctorProfile;
import com.medicine.platform.catalog.domain.DoctorProfileRepository;
import com.medicine.platform.common.api.ErrorCode;
import com.medicine.platform.common.api.PageQuery;
import com.medicine.platform.common.api.PageResponse;
import com.medicine.platform.common.exception.BizException;
import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.common.security.Role;
import com.medicine.platform.identity.domain.User;
import com.medicine.platform.identity.domain.UserRepository;
import com.medicine.platform.identity.domain.UserStatus;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 管理员账号维护应用服务：列表、创建、状态变更与重置密码。
 */
@Service
public class UserAdminService {

    private final UserRepository userRepository;
    private final DoctorProfileRepository doctorProfileRepository;
    private final PasswordEncoder passwordEncoder;

    public UserAdminService(UserRepository userRepository,
                            DoctorProfileRepository doctorProfileRepository,
                            PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.doctorProfileRepository = doctorProfileRepository;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * 分页查询用户，按 id 倒序。
     */
    public PageResponse<User> listUsers(CurrentUser admin, String role, String status, String keyword,
                                        int page, int size) {
        requireAdmin(admin);
        Role roleEnum = parseRole(role);
        UserStatus statusEnum = parseStatus(status);
        String normalizedKeyword = (keyword == null || keyword.isBlank()) ? null : keyword.trim();
        PageQuery paging = PageQuery.of(page, size);
        long total = userRepository.count(roleEnum, statusEnum, normalizedKeyword);
        List<User> users = userRepository.search(roleEnum, statusEnum, normalizedKeyword,
                (int) paging.offset(), paging.size());
        return PageResponse.of(users, paging.page(), paging.size(), paging.total(total));
    }

    /**
     * 创建账号；医生需在同一事务里写 doctor_profile。
     */
    @Transactional
    public User createUser(CurrentUser admin, String phone, String password, String name, Role role,
                           Long departmentId, String title, String specialty, BigDecimal consultationFee,
                           String introduction, Boolean online) {
        requireAdmin(admin);
        if (role == Role.PATIENT) {
            throw new BizException(ErrorCode.INVALID_ARGUMENT.getCode(), "不支持通过管理后台创建患者账号");
        }
        if (role == Role.DOCTOR
                && (departmentId == null
                    || title == null || title.isBlank()
                    || specialty == null || specialty.isBlank()
                    || consultationFee == null)) {
            throw new BizException(ErrorCode.INVALID_ARGUMENT.getCode(), "创建医生需填写科室、职称、擅长、问诊价");
        }
        User user = new User();
        user.setPhone(phone.trim());
        user.setPassword(passwordEncoder.encode(password));
        user.setName(name.trim());
        user.setRole(role);
        user.setStatus(UserStatus.ACTIVE);
        try {
            userRepository.save(user);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.DUPLICATE_PHONE);
        }
        if (role == Role.DOCTOR) {
            DoctorProfile profile = DoctorProfile.create(
                    user.getId(), departmentId, title.trim(), specialty.trim(), consultationFee,
                    introduction, online == null ? false : online, LocalDateTime.now());
            doctorProfileRepository.insert(profile);
        }
        return user;
    }

    /**
     * 修改账号状态，管理员不能停用自己。
     */
    @Transactional
    public void updateStatus(CurrentUser admin, Long id, UserStatus status) {
        requireAdmin(admin);
        if (id.equals(admin.userId())) {
            throw new BizException(ErrorCode.INVALID_ARGUMENT.getCode(), "不能停用自己");
        }
        userRepository.findById(id).orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND));
        userRepository.updateStatus(id, status);
    }

    /**
     * 重置密码，入库 BCrypt 摘要。
     */
    @Transactional
    public void resetPassword(CurrentUser admin, Long id, String newPassword) {
        requireAdmin(admin);
        userRepository.findById(id).orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND));
        userRepository.updatePassword(id, passwordEncoder.encode(newPassword));
    }

    private void requireAdmin(CurrentUser user) {
        if (user.role() != Role.ADMIN) {
            throw new BizException(ErrorCode.FORBIDDEN);
        }
    }

    private Role parseRole(String role) {
        if (role == null || role.isBlank()) {
            return null;
        }
        try {
            return Role.valueOf(role);
        } catch (IllegalArgumentException ex) {
            throw new BizException(ErrorCode.INVALID_ARGUMENT.getCode(), "无效的角色");
        }
    }

    private UserStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return UserStatus.valueOf(status);
        } catch (IllegalArgumentException ex) {
            throw new BizException(ErrorCode.INVALID_ARGUMENT.getCode(), "无效的状态");
        }
    }
}
