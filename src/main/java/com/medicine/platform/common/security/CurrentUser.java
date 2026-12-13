package com.medicine.platform.common.security;

/**
 * 当前登录用户上下文，由 {@link JwtAuthenticationFilter} 从 JWT 解析后放入 SecurityContext。
 *
 * @param userId 用户 ID
 * @param role   角色
 * @param name   姓名
 * @param tokenId 当前会话的 JWT ID
 * @param expiresAt 到期时间（Unix 秒）
 * @param accountVersion 签发时的账号版本
 */
public record CurrentUser(Long userId, Role role, String name, String tokenId, long expiresAt, int accountVersion) {
    /** 非令牌上下文不携带可用的会话标识。 */
    public CurrentUser(Long userId, Role role, String name) {
        this(userId, role, name, null, 0, -1);
    }
}
