package com.medicine.platform.common.config;

import java.io.IOException;
import java.util.List;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.medicine.platform.common.api.ApiResponse;
import com.medicine.platform.common.api.ErrorCode;
import com.medicine.platform.common.security.JwtAuthenticationFilter;
import com.medicine.platform.common.security.Permission;

import jakarta.servlet.http.HttpServletResponse;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Spring Security：无状态 JWT 认证 + 「URL 规则 → 权限点」授权，统一 401/403 的 JSON 输出。
 *
 * <p>对应系统设计 §6.6.1 的鉴权流水线：第 1 道认证在本类的过滤器链，
 * 第 2 道角色/权限点由下面的 {@link #RULES} 声明（权限点来自
 * {@link com.medicine.platform.common.security.RolePermissionRegistry}，由 JWT 过滤器注入 authority），
 * 第 3 道归属、第 4 道状态由应用层与领域层负责。</p>
 *
 * <p>为什么把规则写成数据而不是散落的 {@code @PreAuthorize}：URL 与方法是一张可遍历的清单，
 * 便于测试「每个权限点编码都存在」「同一路径不会被两条规则抢走」，
 * 也避免注解字符串里的拼写错误只能在运行时暴露。</p>
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    /**
     * 接口级权限规则，按声明顺序匹配，先声明先生效（窄路径放在宽路径前面）。
     *
     * @param method        HTTP 方法
     * @param pattern       Ant 风格路径
     * @param authorities   任一命中即放行；取值来自 {@link Permission#code()}
     */
    record ApiRule(HttpMethod method, String pattern, String... authorities) {
    }

    /** 本系统全部受保护接口的权限规则。 */
    static final List<ApiRule> RULES = List.of(
            /* 认证 */
            new ApiRule(HttpMethod.GET, "/api/v1/auth/me", Permission.AUTH_ME.code()),
            new ApiRule(HttpMethod.POST, "/api/v1/auth/logout", Permission.AUTH_ME.code()),

            /* 基础数据 */
            new ApiRule(HttpMethod.GET, "/api/v1/departments", Permission.CATALOG_READ_ALL.code()),
            new ApiRule(HttpMethod.GET, "/api/v1/doctors", Permission.CATALOG_READ_ALL.code()),
            new ApiRule(HttpMethod.GET, "/api/v1/doctors/*", Permission.CATALOG_READ_ALL.code()),
            new ApiRule(HttpMethod.GET, "/api/v1/drugs", Permission.DRUG_READ_ALL.code()),
            new ApiRule(HttpMethod.POST, "/api/v1/drugs", Permission.DRUG_MANAGE_ALL.code()),
            new ApiRule(HttpMethod.PUT, "/api/v1/drugs/*", Permission.DRUG_MANAGE_ALL.code()),
            new ApiRule(HttpMethod.PATCH, "/api/v1/drugs/*/safety", Permission.DRUG_MANAGE_ALL.code()),
            new ApiRule(HttpMethod.GET, "/api/v1/drugs/*/safety", Permission.DRUG_MANAGE_ALL.code()),
            new ApiRule(HttpMethod.PATCH, "/api/v1/drugs/*/status", Permission.DRUG_MANAGE_ALL.code()),
            new ApiRule(HttpMethod.PATCH, "/api/v1/drugs/*/price", Permission.DRUG_MANAGE_ALL.code()),

            /* 问诊订单：读写分开，写操作必须命中具体动作的权限点 */
            new ApiRule(HttpMethod.POST, "/api/v1/consultation-orders", Permission.ORDER_CREATE_OWN.code()),
            new ApiRule(HttpMethod.POST, "/api/v1/consultation-orders/*/pay", Permission.ORDER_PAY_OWN.code()),
            new ApiRule(HttpMethod.POST, "/api/v1/consultation-orders/*/cancel", Permission.ORDER_CANCEL_OWN.code()),
            new ApiRule(HttpMethod.POST, "/api/v1/consultation-orders/*/accept",
                    Permission.ORDER_ACCEPT_ASSIGNED.code()),
            new ApiRule(HttpMethod.POST, "/api/v1/consultation-orders/*/refuse",
                    Permission.ORDER_REJECT_ASSIGNED.code()),
            new ApiRule(HttpMethod.GET, "/api/v1/consultation-orders/*/prescription-completion-status",
                    Permission.ORDER_FINISH_ASSIGNED.code()),
            new ApiRule(HttpMethod.POST, "/api/v1/consultation-orders/*/end",
                    Permission.ORDER_FINISH_ASSIGNED.code()),
            new ApiRule(HttpMethod.POST, "/api/v1/consultation-orders/*/refund",
                    Permission.ORDER_REFUND_ALL.code()),
            new ApiRule(HttpMethod.GET, "/api/v1/consultation-orders",
                    Permission.ORDER_READ_OWN.code(),
                    Permission.ORDER_READ_ASSIGNED.code(),
                    Permission.ORDER_READ_ALL.code()),
            new ApiRule(HttpMethod.GET, "/api/v1/consultation-orders/refunds", Permission.ORDER_READ_ALL.code()),
            new ApiRule(HttpMethod.GET, "/api/v1/consultation-orders/refunds/summary", Permission.ORDER_READ_ALL.code()),
            new ApiRule(HttpMethod.GET, "/api/v1/consultation-orders/*",
                    Permission.ORDER_READ_OWN.code(),
                    Permission.ORDER_READ_ASSIGNED.code(),
                    Permission.ORDER_READ_ALL.code()),

            /* 问诊消息：必须是订单参与方（归属由应用层再校验一次） */
            new ApiRule(HttpMethod.GET, "/api/v1/consultation-orders/*/messages/images/*",
                    Permission.MESSAGE_READ_ORDER.code()),
            new ApiRule(HttpMethod.POST, "/api/v1/consultation-orders/*/messages/images",
                    Permission.MESSAGE_SEND_ORDER.code()),
            new ApiRule(HttpMethod.GET, "/api/v1/consultation-orders/*/messages/window",
                    Permission.MESSAGE_READ_ORDER.code()),
            new ApiRule(HttpMethod.GET, "/api/v1/consultation-orders/*/messages",
                    Permission.MESSAGE_READ_ORDER.code()),
            new ApiRule(HttpMethod.POST, "/api/v1/consultation-orders/*/messages",
                    Permission.MESSAGE_SEND_ORDER.code()),

            /* 医生评价 */
            new ApiRule(HttpMethod.POST, "/api/v1/consultation-orders/*/review",
                    Permission.REVIEW_CREATE_OWN.code()),
            new ApiRule(HttpMethod.GET, "/api/v1/consultation-orders/*/review",
                    Permission.REVIEW_READ_OWN.code(),
                    Permission.REVIEW_READ_ASSIGNED.code(),
                    Permission.REVIEW_READ_ALL.code()),
            new ApiRule(HttpMethod.GET, "/api/v1/doctors/*/reviews",
                    Permission.CATALOG_READ_ALL.code()),
            new ApiRule(HttpMethod.GET, "/api/v1/doctors/*/rating",
                    Permission.CATALOG_READ_ALL.code()),
            new ApiRule(HttpMethod.PATCH, "/api/v1/admin/reviews/*/status",
                    Permission.REVIEW_MODERATE_ALL.code()),

            /* 处方 */
            new ApiRule(HttpMethod.POST, "/api/v1/consultation-orders/*/prescriptions",
                    Permission.PRESCRIPTION_CREATE_ASSIGNED.code()),
            new ApiRule(HttpMethod.GET, "/api/v1/consultation-orders/*/prescriptions",
                    Permission.PRESCRIPTION_READ_OWN.code(),
                    Permission.PRESCRIPTION_READ_REVIEW.code(),
                    Permission.PRESCRIPTION_READ_ALL.code()),
            new ApiRule(HttpMethod.GET, "/api/v1/prescriptions/*/timeline",
                    Permission.PRESCRIPTION_READ_OWN.code(),
                    Permission.PRESCRIPTION_READ_REVIEW.code(),
                    Permission.PRESCRIPTION_READ_ALL.code()),
            new ApiRule(HttpMethod.GET, "/api/v1/prescriptions/*/risks",
                    Permission.PRESCRIPTION_READ_OWN.code(),
                    Permission.PRESCRIPTION_READ_REVIEW.code(),
                    Permission.PRESCRIPTION_READ_ALL.code()),
            new ApiRule(HttpMethod.GET, "/api/v1/prescriptions",
                    Permission.PRESCRIPTION_READ_OWN.code()),
            new ApiRule(HttpMethod.GET, "/api/v1/prescriptions/*",
                    Permission.PRESCRIPTION_READ_OWN.code(),
                    Permission.PRESCRIPTION_READ_REVIEW.code(),
                    Permission.PRESCRIPTION_READ_ALL.code()),
            new ApiRule(HttpMethod.PUT, "/api/v1/prescriptions/*", Permission.PRESCRIPTION_EDIT_OWN.code()),
            new ApiRule(HttpMethod.POST, "/api/v1/prescriptions/*/submit",
                    Permission.PRESCRIPTION_SUBMIT_OWN.code()),
            new ApiRule(HttpMethod.POST, "/api/v1/prescriptions/*/withdraw",
                    Permission.PRESCRIPTION_WITHDRAW_OWN.code()),
            new ApiRule(HttpMethod.POST, "/api/v1/prescriptions/*/cancel",
                    Permission.PRESCRIPTION_CANCEL_OWN.code()),
            new ApiRule(HttpMethod.POST, "/api/v1/prescriptions/*/approve",
                    Permission.PRESCRIPTION_REVIEW_ALL.code()),
            new ApiRule(HttpMethod.POST, "/api/v1/prescriptions/*/reject",
                    Permission.PRESCRIPTION_REVIEW_ALL.code()),
            new ApiRule(HttpMethod.POST, "/api/v1/prescriptions/*/dispense",
                    Permission.PRESCRIPTION_DISPENSE_ALL.code()),
            new ApiRule(HttpMethod.GET, "/api/v1/pharmacy/prescriptions",
                    Permission.PRESCRIPTION_READ_REVIEW.code(),
                    Permission.PRESCRIPTION_READ_ALL.code()),

            /* 管理端 */
            new ApiRule(HttpMethod.GET, "/api/v1/admin/users", Permission.ACCOUNT_MANAGE_ALL.code()),
            new ApiRule(HttpMethod.POST, "/api/v1/admin/users", Permission.ACCOUNT_MANAGE_ALL.code()),
            new ApiRule(HttpMethod.PATCH, "/api/v1/admin/users/*/status", Permission.ACCOUNT_MANAGE_ALL.code()),
            new ApiRule(HttpMethod.POST, "/api/v1/admin/users/*/reset-password",
                    Permission.ACCOUNT_MANAGE_ALL.code()),
            new ApiRule(HttpMethod.GET, "/api/v1/admin/stats/**", Permission.STATS_READ_ALL.code()),
            new ApiRule(HttpMethod.GET, "/api/v1/admin/audit-logs", Permission.AUDIT_READ_ALL.code()));

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final ObjectMapper objectMapper;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter, ObjectMapper objectMapper) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.objectMapper = objectMapper;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> {
                    // 匿名接口：登录、注册、接口文档
                    auth.requestMatchers("/api/v1/auth/login", "/api/v1/auth/register",
                            "/api/v1/auth/forgot-password").permitAll();
                    auth.requestMatchers("/api/v1/health").permitAll();
                    auth.requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll();
                    // 第 2 道闸门：URL 规则 → 权限点
                    RULES.forEach(rule -> auth.requestMatchers(rule.method(), rule.pattern())
                            .hasAnyAuthority(rule.authorities()));
                    auth.anyRequest().authenticated();
                })
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(authenticationEntryPoint())
                        .accessDeniedHandler(accessDeniedHandler()))
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    private AuthenticationEntryPoint authenticationEntryPoint() {
        return (request, response, authException) ->
                writeError(response, HttpStatus.UNAUTHORIZED, ErrorCode.UNAUTHORIZED);
    }

    private AccessDeniedHandler accessDeniedHandler() {
        return (request, response, accessDeniedException) ->
                writeError(response, HttpStatus.FORBIDDEN, ErrorCode.FORBIDDEN);
    }

    private void writeError(HttpServletResponse response, HttpStatus status, ErrorCode errorCode) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getWriter(), ApiResponse.error(errorCode.getCode(), errorCode.getMessage()));
    }
}
