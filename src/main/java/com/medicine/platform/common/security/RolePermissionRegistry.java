package com.medicine.platform.common.security;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * 角色 → 权限点静态映射：{@link Permission} 与《系统设计规格说明书》§6.4 矩阵的一一实现。
 *
 * <p>「角色有没有这个功能」只在这里回答一次，不在业务代码里散落 {@code role() != X}；
 * 归属与状态仍由应用层、领域层分别负责（ADR-012）。</p>
 *
 * <p>改动本类等于改动权限契约：必须同步 §6.3/§6.4 两张表，否则
 * {@code RolePermissionRegistryTest} 的矩阵断言会失败。</p>
 */
public final class RolePermissionRegistry {

    private static final Map<Role, Set<Permission>> GRANTS;

    static {
        Map<Role, Set<Permission>> grants = new EnumMap<>(Role.class);

        grants.put(Role.PATIENT, EnumSet.of(
                Permission.AUTH_LOGIN,
                Permission.AUTH_ME,
                Permission.CATALOG_READ_ALL,
                Permission.ORDER_CREATE_OWN,
                Permission.ORDER_PAY_OWN,
                Permission.ORDER_CANCEL_OWN,
                Permission.ORDER_READ_OWN,
                Permission.MESSAGE_SEND_ORDER,
                Permission.MESSAGE_READ_ORDER,
                Permission.PRESCRIPTION_READ_OWN,
                Permission.REVIEW_CREATE_OWN,
                Permission.REVIEW_READ_OWN));
        grants.put(Role.DOCTOR, EnumSet.of(
                Permission.AUTH_LOGIN,
                Permission.AUTH_ME,
                Permission.CATALOG_READ_ALL,
                Permission.DRUG_READ_ALL,
                Permission.ORDER_READ_ASSIGNED,
                Permission.ORDER_ACCEPT_ASSIGNED,
                Permission.ORDER_REJECT_ASSIGNED,
                Permission.ORDER_FINISH_ASSIGNED,
                Permission.MESSAGE_SEND_ORDER,
                Permission.MESSAGE_READ_ORDER,
                Permission.PRESCRIPTION_CREATE_ASSIGNED,
                Permission.PRESCRIPTION_EDIT_OWN,
                Permission.PRESCRIPTION_SUBMIT_OWN,
                Permission.PRESCRIPTION_WITHDRAW_OWN,
                Permission.PRESCRIPTION_CANCEL_OWN,
                Permission.PRESCRIPTION_READ_OWN,
                Permission.REVIEW_READ_ASSIGNED));

        grants.put(Role.PHARMACIST, EnumSet.of(
                Permission.AUTH_LOGIN,
                Permission.AUTH_ME,
                Permission.CATALOG_READ_ALL,
                Permission.DRUG_MANAGE_ALL,
                Permission.DRUG_READ_ALL,
                Permission.PRESCRIPTION_READ_REVIEW,
                Permission.PRESCRIPTION_REVIEW_ALL,
                Permission.PRESCRIPTION_DISPENSE_ALL));

        grants.put(Role.ADMIN, EnumSet.of(
                Permission.AUTH_LOGIN,
                Permission.AUTH_ME,
                Permission.CATALOG_READ_ALL,
                Permission.ACCOUNT_MANAGE_ALL,
                // UC-03 药品目录维护：按项目口径，管理员与药师都可维护（前端已给管理员留入口）。
                Permission.DRUG_MANAGE_ALL,
                Permission.DRUG_READ_ALL,
                Permission.ORDER_READ_ALL,
                Permission.ORDER_REFUND_ALL,
                Permission.PRESCRIPTION_READ_ALL,
                Permission.REVIEW_READ_ALL,
                Permission.REVIEW_MODERATE_ALL,
                Permission.STATS_READ_ALL,
                Permission.AUDIT_READ_ALL));

        Map<Role, Set<Permission>> readOnly = new EnumMap<>(Role.class);
        grants.forEach((role, permissions) -> readOnly.put(role, Collections.unmodifiableSet(permissions)));
        GRANTS = Collections.unmodifiableMap(readOnly);
    }

    private RolePermissionRegistry() {
    }

    /** 该角色是否具备该功能权限；不涉及「是不是他的数据」。 */
    public static boolean permits(Role role, Permission permission) {
        return role != null && permission != null && GRANTS.getOrDefault(role, Set.of()).contains(permission);
    }

    /** 该角色的全部权限点，供 JWT 过滤器注入 authority。 */
    public static Set<Permission> permissionsOf(Role role) {
        return GRANTS.getOrDefault(role, Set.of());
    }

    /** 该角色的权限点编码集合，即 Spring Security 中 {@code hasAuthority(...)} 的取值。 */
    public static Set<String> codesOf(Role role) {
        Set<String> codes = new LinkedHashSet<>();
        permissionsOf(role).forEach(permission -> codes.add(permission.code()));
        return Collections.unmodifiableSet(codes);
    }
}
