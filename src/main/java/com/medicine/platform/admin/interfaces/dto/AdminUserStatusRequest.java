package com.medicine.platform.admin.interfaces.dto;

import com.medicine.platform.identity.domain.UserStatus;

import jakarta.validation.constraints.NotNull;

/**
 * 管理员修改账号状态请求体。
 */
public record AdminUserStatusRequest(
        @NotNull(message = "状态不能为空") UserStatus status) {
}
