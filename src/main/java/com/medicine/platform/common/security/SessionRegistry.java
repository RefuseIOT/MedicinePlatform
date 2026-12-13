package com.medicine.platform.common.security;

/** 签名验证后检查账号版本和单个会话的撤销状态。 */
public interface SessionRegistry {

    boolean isActive(CurrentUser user);

    void revoke(CurrentUser user);
}
