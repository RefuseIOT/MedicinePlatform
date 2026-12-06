package com.medicine.platform.identity.domain;

import java.util.Optional;

/**
 * 用户仓储接口（端口），由 infrastructure 层实现。
 */
public interface UserRepository {

    Optional<User> findByPhone(String phone);

    Optional<User> findById(Long id);

    /**
     * 新增用户，返回数据库生成的主键。手机号重复由唯一索引抛出，调用方转业务异常。
     */
    Long save(User user);

    /**
     * 记录登录成功时间。登录失败不调用，避免把失败尝试写成“最近登录”。
     */
    void updateLastLoginAt(Long userId);
}
