package com.medicine.platform.identity.infrastructure;

import java.time.Instant;

import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.common.security.SessionRegistry;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Repository;

@Repository
public class SessionRegistryImpl implements SessionRegistry {

    private final UserMapper users;

    public SessionRegistryImpl(UserMapper users) {
        this.users = users;
    }

    @Override
    public boolean isActive(CurrentUser user) {
        return users.isSessionActive(user);
    }

    @Override
    public void revoke(CurrentUser user) {
        users.revokeToken(user);
    }

    /** 已过期的 JWT 由签名解析器拒绝，撤销记录可以安全移除。 */
    @Scheduled(initialDelay = 60000, fixedDelay = 3600000)
    public void purgeExpired() {
        users.purgeExpiredTokens(Instant.now().getEpochSecond());
    }
}
