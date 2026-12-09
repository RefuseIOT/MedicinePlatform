package com.medicine.platform.prescription.infrastructure;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

/**
 * 机器预审用的药品安全属性查询（只读）。
 */
@Mapper
public interface DrugSafetyMapper {

    @Select("""
            SELECT id, name, strength, dose_unit, max_daily_dose, max_days,
                   allergen, antibiotic_level
            FROM drug
            WHERE id = #{id}
            """)
    DrugSafetyRow findById(Long id);
}
