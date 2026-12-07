package com.medicine.platform.admin.interfaces.dto;

import java.math.BigDecimal;

import com.medicine.platform.common.security.Role;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 管理员创建账号请求体。医生专属字段（departmentId/title/specialty/consultationFee）
 * 仅在 role=DOCTOR 时由服务端校验必填。
 */
public record AdminUserCreateRequest(
        @NotBlank(message = "手机号不能为空")
        @Pattern(regexp = "^1[3-9]\\d{9}$", message = "手机号格式不正确")
        String phone,
        @NotBlank(message = "密码不能为空")
        @Size(min = 6, max = 64, message = "密码长度需在 6~64 位之间")
        String password,
        @NotBlank(message = "姓名不能为空")
        @Size(max = 50, message = "姓名不能超过 50 字")
        String name,
        @NotNull(message = "角色不能为空")
        Role role,
        Long departmentId,
        String title,
        String specialty,
        BigDecimal consultationFee,
        String introduction,
        Boolean online) {
}
