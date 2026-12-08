package com.medicine.platform.catalog.interfaces.dto;

import java.math.BigDecimal;

import com.medicine.platform.catalog.domain.Drug;
import com.medicine.platform.catalog.domain.DrugStatus;

/**
 * 药品视图对象。Long 与 BigDecimal 由全局 Jackson 配置序列化为字符串，
 * version 为 int 保持数字，status 序列化为枚举名。
 */
public record DrugVO(Long id, String code, String name, String specification,
                     BigDecimal unitPrice, boolean prescriptionRequired,
                     DrugStatus status, int version) {

    /**
     * 由药品聚合构建视图对象。
     */
    public static DrugVO from(Drug drug) {
        return new DrugVO(
                drug.getId(),
                drug.getCode(),
                drug.getName(),
                drug.getSpecification(),
                drug.getUnitPrice(),
                drug.isPrescriptionRequired(),
                drug.getStatus(),
                drug.getVersion());
    }
}
