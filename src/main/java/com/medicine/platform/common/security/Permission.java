package com.medicine.platform.common.security;

/**
 * 权限点：角色是否具备某项功能的唯一代码登记处。
 *
 * <p>对应《系统设计规格说明书》§6.3 的权限点清单与 §6.4 的「角色 × 用例」矩阵，
 * 由 {@link RolePermissionRegistry} 做「角色 → 权限点」静态映射（ADR-012）：
 * 本期不建 {@code sys_role}/{@code sys_permission} 表，权限变更走代码与评审。</p>
 *
 * <p>权限点只回答「这个角色有没有这个功能权限」，属于鉴权四道闸门里的第 2 道；
 * 第 3 道「归属」由应用层的带归属条件 SQL 负责，第 4 道「状态」由领域状态机负责。</p>
 */
public enum Permission {

    /* 认证 */
    AUTH_LOGIN("auth:login", "登录"),
    AUTH_ME("auth:me", "查看本人信息"),

    /* 账号与基础数据 */
    ACCOUNT_MANAGE_ALL("account:manage:all", "创建/启停账号、重置密码"),
    CATALOG_READ_ALL("catalog:read:all", "浏览科室与医生"),
    DRUG_MANAGE_ALL("drug:manage:all", "药品新增/修改/停用"),
    DRUG_READ_ALL("drug:read:all", "查看药品目录"),

    /* 问诊订单 */
    ORDER_CREATE_OWN("order:create:own", "创建订单"),
    ORDER_PAY_OWN("order:pay:own", "支付本人订单"),
    ORDER_CANCEL_OWN("order:cancel:own", "取消本人订单"),
    ORDER_READ_OWN("order:read:own", "查看本人订单"),
    ORDER_READ_ASSIGNED("order:read:assigned", "查看本人接诊订单"),
    ORDER_READ_ALL("order:read:all", "订单全量只读"),
    ORDER_ACCEPT_ASSIGNED("order:accept:assigned", "接诊"),
    ORDER_REJECT_ASSIGNED("order:reject:assigned", "拒诊"),
    ORDER_FINISH_ASSIGNED("order:finish:assigned", "结束问诊"),
    ORDER_REFUND_ALL("order:refund:all", "退款登记"),

    /* 问诊消息 */
    MESSAGE_SEND_ORDER("message:send:order", "订单内发消息"),
    MESSAGE_READ_ORDER("message:read:order", "订单内读消息"),

    /* 处方 */
    PRESCRIPTION_CREATE_ASSIGNED("prescription:create:assigned", "为本人接诊订单开方"),
    PRESCRIPTION_EDIT_OWN("prescription:edit:own", "编辑草稿/驳回处方"),
    PRESCRIPTION_SUBMIT_OWN("prescription:submit:own", "提交审核"),
    PRESCRIPTION_WITHDRAW_OWN("prescription:withdraw:own", "撤回"),
    PRESCRIPTION_CANCEL_OWN("prescription:cancel:own", "作废/废弃"),
    PRESCRIPTION_READ_OWN("prescription:read:own", "本人处方"),
    PRESCRIPTION_READ_REVIEW("prescription:read:review", "审方/核销工作范围"),
    PRESCRIPTION_READ_ALL("prescription:read:all", "处方全量只读"),
    PRESCRIPTION_REVIEW_ALL("prescription:review:all", "审核通过/驳回"),
    PRESCRIPTION_DISPENSE_ALL("prescription:dispense:all", "核销发药"),

    /* 医生评价 */
    REVIEW_CREATE_OWN("review:create:own", "评价本人完成的问诊"),
    REVIEW_READ_OWN("review:read:own", "查看本人提交的评价"),
    REVIEW_READ_ASSIGNED("review:read:assigned", "查看本人接诊的评价"),
    REVIEW_READ_ALL("review:read:all", "评价全量只读"),
    REVIEW_MODERATE_ALL("review:moderate:all", "隐藏/恢复违规评价"),

    /* 统计与审计 */
    STATS_READ_ALL("stats:read:all", "统计报表"),
    AUDIT_READ_ALL("audit:read:all", "操作日志查询");

    private final String code;
    private final String description;

    Permission(String code, String description) {
        this.code = code;
        this.description = description;
    }

    /** 稳定性契约：作为 Spring Security 的 authority 字符串使用，如 {@code hasAuthority('order:pay:own')}。 */
    public String code() {
        return code;
    }

    public String description() {
        return description;
    }
}
