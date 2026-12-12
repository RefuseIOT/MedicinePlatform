package com.medicine.platform.catalog.interfaces.dto;

import java.math.BigDecimal;

import com.medicine.platform.catalog.domain.Drug;
import com.medicine.platform.catalog.domain.DrugStatus;

/**
 * 药品视图对象。Long 与 BigDecimal 由全局 Jackson 配置序列化为字符串，
 * version 为 int 保持数字，status 序列化为枚举名。
 *
 * <p>{@code strength + doseUnit} 是药品安全参数里的「每个最小单位含量」，
 * 开方页需要它把「每次 0.5 g」换算成最小单位数（如 2 粒），从而在克/毫克/粒之间
 * 切换单位时保持总量与金额一致。它们来自 drug 表的 V7 列，缺失时为 null，
 * 历史行为（不折算）保持不变。</p>
 */
public record DrugVO(Long id, String code, String name, String specification,
                     BigDecimal unitPrice, boolean prescriptionRequired,
                     DrugStatus status, int version, BigDecimal strength, String doseUnit) {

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
                drug.getVersion(),
                drug.getStrength(),
                drug.getDoseUnit());
    }
}
