package com.medicine.platform.common.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.medicine.platform.common.security.Permission;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.util.AntPathMatcher;

/**
 * URL 权限规则单测：保证 {@link SecurityConfig#RULES} 这张「接口 → 权限点」清单不会写错。
 *
 * <p>这类规则一旦拼错，只会在运行时表现为「合法用户被 403」或「接口裸奔」，
 * 用单测把编码合法性、动作对应关系与规则遮蔽顺序钉死。</p>
 */
class SecurityConfigRuleTest {

    private static final Set<String> KNOWN_CODES = Arrays.stream(Permission.values())
            .map(Permission::code)
            .collect(Collectors.toUnmodifiableSet());

    @Test
    @DisplayName("每条规则的权限点编码都来自 Permission 枚举")
    void everyRuleUsesKnownPermissionCodes() {
        for (SecurityConfig.ApiRule rule : SecurityConfig.RULES) {
            assertThat(rule.authorities())
                    .as("规则 %s %s 必须至少声明一个权限点", rule.method(), rule.pattern())
                    .isNotEmpty();
            for (String authority : rule.authorities()) {
                assertThat(KNOWN_CODES)
                        .as("规则 %s %s 里的编码 %s 不是合法的权限点", rule.method(), rule.pattern(), authority)
                        .contains(authority);
            }
        }
    }

    @Test
    @DisplayName("同一方法 + 路径不能声明两次")
    void noRuleIsDeclaredTwice() {
        Set<String> seen = new HashSet<>();
        for (SecurityConfig.ApiRule rule : SecurityConfig.RULES) {
            String key = rule.method() + " " + rule.pattern();
            assertThat(seen.add(key)).as("重复的规则：%s", key).isTrue();
        }
    }

    @Test
    @DisplayName("窄规则不会被前面的宽规则遮蔽")
    void noRuleIsShadowedByAnEarlierOne() {
        AntPathMatcher matcher = new AntPathMatcher();
        List<SecurityConfig.ApiRule> rules = SecurityConfig.RULES;
        for (int i = 0; i < rules.size(); i++) {
            for (int j = i + 1; j < rules.size(); j++) {
                SecurityConfig.ApiRule earlier = rules.get(i);
                SecurityConfig.ApiRule later = rules.get(j);
                if (!earlier.method().equals(later.method())) {
                    continue;
                }
                String sample = later.pattern().replace("**", "1/2").replace("*", "1");
                assertThat(matcher.match(earlier.pattern(), sample))
                        .as("规则 %s %s 已被更早的规则 %s %s 遮蔽，后者永远不会生效",
                                later.method(), later.pattern(), earlier.method(), earlier.pattern())
                        .isFalse();
            }
        }
    }

    @Test
    @DisplayName("每个写操作都映射到与之对应的那个权限点")
    void actionEndpointsMapToTheMatchingPermission() {
        assertThat(authoritiesOf(HttpMethod.POST, "/api/v1/consultation-orders"))
                .containsExactly("order:create:own");
        assertThat(authoritiesOf(HttpMethod.POST, "/api/v1/consultation-orders/*/pay"))
                .containsExactly("order:pay:own");
        assertThat(authoritiesOf(HttpMethod.POST, "/api/v1/consultation-orders/*/cancel"))
                .containsExactly("order:cancel:own");
        assertThat(authoritiesOf(HttpMethod.POST, "/api/v1/consultation-orders/*/accept"))
                .containsExactly("order:accept:assigned");
        assertThat(authoritiesOf(HttpMethod.POST, "/api/v1/consultation-orders/*/refund"))
                .containsExactly("order:refund:all");
        assertThat(authoritiesOf(HttpMethod.POST, "/api/v1/prescriptions/*/withdraw"))
                .containsExactly("prescription:withdraw:own");
        assertThat(authoritiesOf(HttpMethod.POST, "/api/v1/prescriptions/*/approve"))
                .containsExactly("prescription:review:all");
        assertThat(authoritiesOf(HttpMethod.POST, "/api/v1/prescriptions/*/dispense"))
                .containsExactly("prescription:dispense:all");
        assertThat(authoritiesOf(HttpMethod.POST, "/api/v1/drugs"))
                .containsExactly("drug:manage:all");
        assertThat(authoritiesOf(HttpMethod.PATCH, "/api/v1/drugs/*/price"))
                .containsExactly("drug:manage:all");
        assertThat(authoritiesOf(HttpMethod.POST, "/api/v1/admin/users"))
                .containsExactly("account:manage:all");
        assertThat(authoritiesOf(HttpMethod.POST, "/api/v1/consultation-orders/*/review"))
                .containsExactly("review:create:own");
        assertThat(authoritiesOf(HttpMethod.PATCH, "/api/v1/admin/reviews/*/status"))
                .containsExactly("review:moderate:all");
    }

    @Test
    @DisplayName("读接口把有权查看的角色都放进来，避免把管理员或药师挡在门外")
    void sharedReadEndpointsAllowEveryDocumentedReader() {
        assertThat(authoritiesOf(HttpMethod.GET, "/api/v1/prescriptions/*"))
                .containsExactlyInAnyOrder("prescription:read:own", "prescription:read:review",
                        "prescription:read:all");
        assertThat(authoritiesOf(HttpMethod.GET, "/api/v1/consultation-orders"))
                .containsExactlyInAnyOrder("order:read:own", "order:read:assigned", "order:read:all");
        assertThat(authoritiesOf(HttpMethod.GET, "/api/v1/drugs"))
                .containsExactly("drug:read:all");
        assertThat(authoritiesOf(HttpMethod.GET, "/api/v1/pharmacy/prescriptions"))
                .containsExactlyInAnyOrder("prescription:read:review", "prescription:read:all");
        assertThat(authoritiesOf(HttpMethod.GET, "/api/v1/prescriptions"))
                .containsExactly("prescription:read:own");
    }

    @Test
    @DisplayName("药品维护对药师与管理员都放行（UC-03 本项目口径）")
    void drugManagementIsOpenToPharmacistAndAdmin() {
        assertThat(Permission.DRUG_MANAGE_ALL.code()).isEqualTo("drug:manage:all");
        assertThat(authoritiesOf(HttpMethod.POST, "/api/v1/drugs")).contains("drug:manage:all");
    }

    private static List<String> authoritiesOf(HttpMethod method, String pattern) {
        return SecurityConfig.RULES.stream()
                .filter(rule -> rule.method().equals(method) && rule.pattern().equals(pattern))
                .findFirst()
                .map(rule -> Arrays.asList(rule.authorities()))
                .orElseThrow(() -> new AssertionError("没有找到规则：" + method + " " + pattern));
    }
}
