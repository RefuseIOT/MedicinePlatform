package com.medicine.platform.common.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 权限矩阵单测：把《系统设计规格说明书》§6.3（权限点清单）与 §6.4（角色 × 用例矩阵）
 * 抄成期望值，再与 {@link RolePermissionRegistry} 双向比对。
 *
 * <p>这条测试就是 ADR-012 里写的「新增接口必须同时补权限点与越权测试，漏加会被矩阵单测发现」：
 * 加错角色、漏加角色、加了权限点忘了登记，都会在这里红。</p>
 */
class RolePermissionRegistryTest {

    /** 期望矩阵：权限点 → 具备该权限的角色。改动权限必须同时改这里与设计文档。 */
    private static final Map<Permission, Set<Role>> EXPECTED = new EnumMap<>(Permission.class);

    static {
        grant(Permission.AUTH_LOGIN, Role.PATIENT, Role.DOCTOR, Role.PHARMACIST, Role.ADMIN);
        grant(Permission.AUTH_ME, Role.PATIENT, Role.DOCTOR, Role.PHARMACIST, Role.ADMIN);
        grant(Permission.ACCOUNT_MANAGE_ALL, Role.ADMIN);
        grant(Permission.CATALOG_READ_ALL, Role.PATIENT, Role.DOCTOR, Role.PHARMACIST, Role.ADMIN);
        grant(Permission.DRUG_MANAGE_ALL, Role.PHARMACIST, Role.ADMIN);
        grant(Permission.DRUG_READ_ALL, Role.DOCTOR, Role.PHARMACIST, Role.ADMIN);

        grant(Permission.ORDER_CREATE_OWN, Role.PATIENT);
        grant(Permission.ORDER_PAY_OWN, Role.PATIENT);
        grant(Permission.ORDER_CANCEL_OWN, Role.PATIENT);
        grant(Permission.ORDER_READ_OWN, Role.PATIENT);
        grant(Permission.ORDER_READ_ASSIGNED, Role.DOCTOR);
        grant(Permission.ORDER_READ_ALL, Role.ADMIN);
        grant(Permission.ORDER_ACCEPT_ASSIGNED, Role.DOCTOR);
        grant(Permission.ORDER_REJECT_ASSIGNED, Role.DOCTOR);
        grant(Permission.ORDER_FINISH_ASSIGNED, Role.DOCTOR);
        grant(Permission.ORDER_REFUND_ALL, Role.ADMIN);

        grant(Permission.MESSAGE_SEND_ORDER, Role.PATIENT, Role.DOCTOR);
        grant(Permission.MESSAGE_READ_ORDER, Role.PATIENT, Role.DOCTOR);

        grant(Permission.PRESCRIPTION_CREATE_ASSIGNED, Role.DOCTOR);
        grant(Permission.PRESCRIPTION_EDIT_OWN, Role.DOCTOR);
        grant(Permission.PRESCRIPTION_SUBMIT_OWN, Role.DOCTOR);
        grant(Permission.PRESCRIPTION_WITHDRAW_OWN, Role.DOCTOR);
        grant(Permission.PRESCRIPTION_CANCEL_OWN, Role.DOCTOR);
        grant(Permission.PRESCRIPTION_READ_OWN, Role.PATIENT, Role.DOCTOR);
        grant(Permission.PRESCRIPTION_READ_REVIEW, Role.PHARMACIST);
        grant(Permission.PRESCRIPTION_READ_ALL, Role.ADMIN);
        grant(Permission.PRESCRIPTION_REVIEW_ALL, Role.PHARMACIST);
        grant(Permission.PRESCRIPTION_DISPENSE_ALL, Role.PHARMACIST);

        grant(Permission.REVIEW_CREATE_OWN, Role.PATIENT);
        grant(Permission.REVIEW_READ_OWN, Role.PATIENT);
        grant(Permission.REVIEW_READ_ASSIGNED, Role.DOCTOR);
        grant(Permission.REVIEW_READ_ALL, Role.ADMIN);
        grant(Permission.REVIEW_MODERATE_ALL, Role.ADMIN);

        grant(Permission.STATS_READ_ALL, Role.ADMIN);
        grant(Permission.AUDIT_READ_ALL, Role.ADMIN);
    }

    private static void grant(Permission permission, Role... roles) {
        EXPECTED.put(permission, EnumSet.copyOf(List.of(roles)));
    }

    @Test
    @DisplayName("每个权限点的角色集合与设计文档 §6.4 一致")
    void everyPermissionMatchesDesignDocument() {
        for (Permission permission : Permission.values()) {
            Set<Role> actual = rolesGrantedBy(permission);
            Set<Role> expected = EXPECTED.getOrDefault(permission, Set.of());
            assertThat(actual)
                    .as("权限点 %s(%s) 的角色集合", permission.name(), permission.code())
                    .isEqualTo(expected);
        }
    }

    @Test
    @DisplayName("每个角色的权限点集合与矩阵一致，不多不少")
    void everyRoleHasExactlyItsDocumentedPermissions() {
        for (Role role : Role.values()) {
            Set<Permission> expected = new HashSet<>();
            EXPECTED.forEach((permission, roles) -> {
                if (roles.contains(role)) {
                    expected.add(permission);
                }
            });
            assertThat(RolePermissionRegistry.permissionsOf(role))
                    .as("角色 %s 的权限点", role)
                    .containsExactlyInAnyOrderElementsOf(expected);
        }
    }

    @Test
    @DisplayName("新增权限点必须同时登记到期望矩阵，否则本测试失败")
    void everyPermissionPointIsCoveredByTheMatrix() {
        assertThat(EXPECTED.keySet()).containsExactlyInAnyOrder(Permission.values());
    }

    @Test
    @DisplayName("权限点编码唯一且与 @PreAuthorize 里的字符串一致")
    void codesAreStableAndUnique() {
        Set<String> codes = new HashSet<>();
        for (Permission permission : Permission.values()) {
            assertThat(permission.code()).isNotBlank().isEqualTo(permission.code().trim());
            assertThat(codes.add(permission.code()))
                    .as("权限点编码 %s 重复", permission.code())
                    .isTrue();
        }
        assertThat(RolePermissionRegistry.codesOf(Role.PATIENT)).contains("order:pay:own", "order:create:own");
        assertThat(RolePermissionRegistry.codesOf(Role.PHARMACIST))
                .contains("prescription:review:all", "prescription:dispense:all", "drug:manage:all")
                .doesNotContain("order:accept:assigned");
        assertThat(RolePermissionRegistry.codesOf(Role.ADMIN))
                .contains("account:manage:all", "stats:read:all", "audit:read:all")
                .doesNotContain("prescription:review:all");
    }

    @Test
    @DisplayName("角色权限不越界：药师不能接诊，医生不能审方，患者不能维护药品")
    void sensitiveActionsAreRoleBound() {
        assertThat(RolePermissionRegistry.permits(Role.PHARMACIST, Permission.ORDER_ACCEPT_ASSIGNED)).isFalse();
        assertThat(RolePermissionRegistry.permits(Role.DOCTOR, Permission.PRESCRIPTION_REVIEW_ALL)).isFalse();
        assertThat(RolePermissionRegistry.permits(Role.PATIENT, Permission.DRUG_MANAGE_ALL)).isFalse();
        // 本项目口径：药品目录维护对药师和管理员同时开放（UC-03）。
        assertThat(RolePermissionRegistry.permits(Role.ADMIN, Permission.DRUG_MANAGE_ALL)).isTrue();
        assertThat(RolePermissionRegistry.permits(Role.PATIENT, Permission.ORDER_REFUND_ALL)).isFalse();
        assertThat(RolePermissionRegistry.permits(Role.DOCTOR, Permission.ORDER_CANCEL_OWN)).isFalse();
        assertThat(RolePermissionRegistry.permits(Role.ADMIN, Permission.PRESCRIPTION_DISPENSE_ALL)).isFalse();
        assertThat(RolePermissionRegistry.permits(Role.DOCTOR, Permission.ORDER_ACCEPT_ASSIGNED)).isTrue();
        assertThat(RolePermissionRegistry.permits(Role.PHARMACIST, Permission.PRESCRIPTION_DISPENSE_ALL)).isTrue();
    }

    private static Set<Role> rolesGrantedBy(Permission permission) {
        Set<Role> roles = EnumSet.noneOf(Role.class);
        for (Role role : Role.values()) {
            if (RolePermissionRegistry.permits(role, permission)) {
                roles.add(role);
            }
        }
        return roles;
    }
}
