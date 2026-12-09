package com.medicine.platform.review.domain;

/**
 * 评价可见状态。患者提交后为 VISIBLE；管理员可因违规隐藏，不物理删除。
 */
public enum ReviewStatus {
    VISIBLE,
    HIDDEN
}
