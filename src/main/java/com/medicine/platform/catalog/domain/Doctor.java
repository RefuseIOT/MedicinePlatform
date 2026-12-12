package com.medicine.platform.catalog.domain;

import java.math.BigDecimal;

/**
 * 医生目录（只读查询模型）。S0 为内存种子数据，S1 起由 doctor_profile 与 sys_user 联表读取。
 *
 * @param consultationFee 问诊价，单位元，两位小数（JSON 序列化为字符串，见 ADR-005）
 */
public record Doctor(
        Long id,
        String name,
        Long departmentId,
        String departmentName,
        String title,
        String specialty,
        String hospital,
        String hospitalLevel,
        BigDecimal consultationFee,
        boolean online,
        BigDecimal ratingAverage,
        long ratingCount) {

    /**
     * 目录查询先由 catalog 仓储返回基础字段，再由应用服务用 review 端口补评分。
     */
    public Doctor withRating(BigDecimal average, long count) {
        return new Doctor(id, name, departmentId, departmentName, title, specialty,
                hospital, hospitalLevel, consultationFee, online, average, count);
    }
}
