package com.medicine.platform.identity.infrastructure;

import java.util.List;

import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.common.security.Role;
import com.medicine.platform.identity.domain.User;
import com.medicine.platform.identity.domain.UserStatus;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * sys_user 的 MyBatis Mapper。列名 snake_case 与字段 camelCase 由 mybatis 配置自动映射。
 */
@Mapper
public interface UserMapper {

    @Select("""
            SELECT EXISTS (
                SELECT 1 FROM sys_user u
                WHERE u.id = #{userId} AND u.status = 'ACTIVE' AND u.role = #{role}
                  AND u.version = #{accountVersion}
                  AND NOT EXISTS (SELECT 1 FROM revoked_jwt WHERE token_id = #{tokenId})
            )
            """)
    boolean isSessionActive(CurrentUser user);

    @Insert("""
            INSERT INTO revoked_jwt (token_id, expires_at) VALUES (#{tokenId}, #{expiresAt})
            ON DUPLICATE KEY UPDATE token_id = token_id
            """)
    void revokeToken(CurrentUser user);

    @Delete("DELETE FROM revoked_jwt WHERE expires_at <= #{now}")
    int purgeExpiredTokens(@Param("now") long now);

    @Select("SELECT id, phone, password, name, role, status, version, created_at, updated_at FROM sys_user WHERE phone = #{phone} LIMIT 1")
    User findByPhone(String phone);

    @Select("SELECT id, phone, password, name, role, status, version, created_at, updated_at FROM sys_user WHERE id = #{id} LIMIT 1")
    User findById(Long id);

    @Update("UPDATE sys_user SET last_login_at = CURRENT_TIMESTAMP(3) WHERE id = #{id}")
    int updateLastLoginAt(Long id);

    @Insert("INSERT INTO sys_user (phone, password, name, role, status) "
            + "VALUES (#{phone}, #{password}, #{name}, #{role}, #{status})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(User user);

    /**
     * 按角色 / 状态 / 关键词分页查询用户，id 倒序。
     */
    @Select("""
            <script>
            SELECT id, phone, password, name, role, status, version, created_at, updated_at
            FROM sys_user
            <where>
              <if test="role != null">AND role = #{role}</if>
              <if test="status != null">AND status = #{status}</if>
              <if test="keyword != null and keyword != ''">
                AND (phone LIKE CONCAT('%', #{keyword}, '%') OR name LIKE CONCAT('%', #{keyword}, '%'))
              </if>
            </where>
            ORDER BY id DESC
            LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<User> search(@Param("role") Role role, @Param("status") UserStatus status,
                      @Param("keyword") String keyword, @Param("offset") int offset, @Param("limit") int limit);

    /**
     * 统计满足角色 / 状态 / 关键词条件的用户总数。
     */
    @Select("""
            <script>
            SELECT COUNT(*)
            FROM sys_user
            <where>
              <if test="role != null">AND role = #{role}</if>
              <if test="status != null">AND status = #{status}</if>
              <if test="keyword != null and keyword != ''">
                AND (phone LIKE CONCAT('%', #{keyword}, '%') OR name LIKE CONCAT('%', #{keyword}, '%'))
              </if>
            </where>
            </script>
            """)
    long count(@Param("role") Role role, @Param("status") UserStatus status, @Param("keyword") String keyword);

    /**
     * 更新账号状态。
     */
    @Update("UPDATE sys_user SET version = version + IF(status = #{status}, 0, 1), status = #{status} WHERE id = #{id}")
    int updateStatus(@Param("id") Long id, @Param("status") UserStatus status);

    /**
     * 更新登录密码。
     */
    @Update("UPDATE sys_user SET password = #{password}, version = version + 1 WHERE id = #{id}")
    int updatePassword(@Param("id") Long id, @Param("password") String password);

    @Update("UPDATE sys_user SET password = #{password}, version = version + 1 WHERE id = #{id} AND role = 'PATIENT' AND status = 'ACTIVE'")
    int resetActivePatientPassword(@Param("id") Long id, @Param("password") String password);
}
