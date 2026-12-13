package com.medicine.platform.identity.infrastructure;

import java.util.List;
import java.util.Optional;

import com.medicine.platform.common.security.Role;
import com.medicine.platform.identity.domain.User;
import com.medicine.platform.identity.domain.UserRepository;
import com.medicine.platform.identity.domain.UserStatus;

import org.springframework.stereotype.Repository;

/**
 * 用户仓储实现：委托 MyBatis Mapper 访问 MySQL。
 */
@Repository
public class UserRepositoryImpl implements UserRepository {

    private final UserMapper userMapper;

    public UserRepositoryImpl(UserMapper userMapper) {
        this.userMapper = userMapper;
    }

    @Override
    public Optional<User> findByPhone(String phone) {
        return Optional.ofNullable(userMapper.findByPhone(phone));
    }

    @Override
    public Optional<User> findById(Long id) {
        return Optional.ofNullable(userMapper.findById(id));
    }

    @Override
    public void updateLastLoginAt(Long userId) {
        userMapper.updateLastLoginAt(userId);
    }

    @Override
    public Long save(User user) {
        userMapper.insert(user);
        return user.getId();
    }

    @Override
    public List<User> search(Role role, UserStatus status, String keyword, int offset, int limit) {
        return userMapper.search(role, status, keyword, offset, limit);
    }

    @Override
    public long count(Role role, UserStatus status, String keyword) {
        return userMapper.count(role, status, keyword);
    }

    @Override
    public int updateStatus(Long id, UserStatus status) {
        return userMapper.updateStatus(id, status);
    }

    @Override
    public int updatePassword(Long id, String password) {
        return userMapper.updatePassword(id, password);
    }

    @Override
    public int resetActivePatientPassword(Long id, String password) {
        return userMapper.resetActivePatientPassword(id, password);
    }
}
