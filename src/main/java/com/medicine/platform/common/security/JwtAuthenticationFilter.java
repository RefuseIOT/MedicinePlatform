package com.medicine.platform.common.security;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 从 Authorization: Bearer &lt;token&gt; 解析 JWT，写入 SecurityContext。
 * 无 token 时放行（由 SecurityConfig 决定是否匿名）；token 非法时清空上下文，交给 401 处理。
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtTokenProvider jwtTokenProvider;

    private final SessionRegistry sessions;

    public JwtAuthenticationFilter(JwtTokenProvider jwtTokenProvider, SessionRegistry sessions) {
        this.sessions = sessions;
        this.jwtTokenProvider = jwtTokenProvider;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith("Bearer ")) {
            try {
                CurrentUser user = jwtTokenProvider.parse(header.substring(7));
                if (!sessions.isActive(user)) {
                    throw new JwtException("登录状态已失效");
                }
                List<GrantedAuthority> authorities = new ArrayList<>();
                authorities.add(new SimpleGrantedAuthority("ROLE_" + user.role().name()));
                // 第 2 道闸门用的权限点：由 Registry 静态映射，接口层可直接写
                // @PreAuthorize("hasAuthority('order:pay:own')")，不必在业务代码里散落角色判断。
                RolePermissionRegistry.permissionsOf(user.role())
                        .forEach(permission -> authorities.add(new SimpleGrantedAuthority(permission.code())));
                var authentication = new UsernamePasswordAuthenticationToken(user, null, authorities);
                authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } catch (JwtException | IllegalArgumentException ex) {
                SecurityContextHolder.clearContext();
            }
        }
        filterChain.doFilter(request, response);
    }
}
