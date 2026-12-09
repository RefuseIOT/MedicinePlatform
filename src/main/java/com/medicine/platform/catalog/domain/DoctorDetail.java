package com.medicine.platform.catalog.domain;

import java.math.BigDecimal;

/**
 * 医生详情只读模型：在目录字段之外补简介，并带评分汇总。
 */
public record DoctorDetail(
        Long id,
        String name,
        Long departmentId,
        String departmentName,
        String title,
        String specialty,
        String introduction,
        BigDecimal consultationFee,
        boolean online,
        BigDecimal ratingAverage,
        long ratingCount) {

    public DoctorDetail withRating(BigDecimal average, long count) {
        return new DoctorDetail(id, name, departmentId, departmentName, title, specialty,
                introduction, consultationFee, online, average, count);
    }
}
