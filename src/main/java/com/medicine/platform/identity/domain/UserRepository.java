package com.medicine.platform.identity.domain;

import java.util.List;
import java.util.Optional;

import com.medicine.platform.common.security.Role;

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

    /**
     * 按角色 / 状态 / 关键词（手机号或姓名模糊）分页查询，id 倒序。
     */
    List<User> search(Role role, UserStatus status, String keyword, int offset, int limit);

    /**
     * 统计满足角色 / 状态 / 关键词条件的用户总数。
     */
    long count(Role role, UserStatus status, String keyword);

    /**
     * 更新账号状态。
     */
    int updateStatus(Long id, UserStatus status);

    /**
     * 更新登录密码（传入 BCrypt 摘要）。
     */
    int updatePassword(Long id, String password);

    /** 写入时再次确认患者账号仍启用。 */
    int resetActivePatientPassword(Long id, String password);
}
