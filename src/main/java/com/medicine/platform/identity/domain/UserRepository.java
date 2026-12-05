package com.medicine.platform.identity.domain;

import java.util.Optional;

/**
 * 用户仓储接口（端口），由 infrastructure 层实现。
 */
public interface UserRepository {

    Optional<User> findByPhone(String phone);

    Optional<User> findById(Long id);

    /**
     * 记录登录成功时间。登录失败不调用，避免把失败尝试写成“最近登录”。
     */
    void updateLastLoginAt(Long userId);
}
