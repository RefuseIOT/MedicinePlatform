package com.medicine.platform.identity.interfaces.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 患者自助找回密码请求。手机号用于定位账号，新密码需要二次确认。
 */
public record ForgotPasswordRequest(

        @NotBlank(message = "手机号不能为空")
        @Pattern(regexp = "^1[3-9]\\d{9}$", message = "手机号格式不正确")
        String phone,

        @NotBlank(message = "新密码不能为空")
        @Size(min = 6, max = 64, message = "密码长度需在 6~64 位之间")
        String newPassword,

        @NotBlank(message = "请再次输入新密码")
        String confirmPassword) {
}
