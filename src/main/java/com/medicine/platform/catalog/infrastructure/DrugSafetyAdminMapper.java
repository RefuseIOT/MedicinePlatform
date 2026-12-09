package com.medicine.platform.catalog.infrastructure;

import java.math.BigDecimal;
import java.util.Map;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 药品安全参数（机器预审用）的维护查询。
 *
 * <p>故意不走 {@code Drug} 聚合：这几个字段只影响审方提示，不参与目录的领域规则，
 * 用一张读/写小表操作比给聚合加 6 个字段更轻。更新时顺手把 version 加一，
 * 这样持有旧版本的目录编辑会拿到 409 而不是静默覆盖。</p>
 */
@Mapper
public interface DrugSafetyAdminMapper {

    @Select("""
            SELECT id AS id, name AS name, strength AS strength, dose_unit AS doseUnit,
                   max_daily_dose AS maxDailyDose, max_days AS maxDays,
                   allergen AS allergen, antibiotic_level AS antibioticLevel,
                   version AS version
            FROM drug
            WHERE id = #{id}
            """)
    Map<String, Object> findSafety(Long id);

    @Update("""
            UPDATE drug
               SET strength = #{strength},
                   dose_unit = #{doseUnit},
                   max_daily_dose = #{maxDailyDose},
                   max_days = #{maxDays},
                   allergen = #{allergen},
                   antibiotic_level = #{antibioticLevel},
                   version = version + 1,
                   updated_at = now(3)
             WHERE id = #{id} AND version = #{version}
            """)
    int updateSafety(@Param("id") Long id,
                     @Param("version") Integer version,
                     @Param("strength") BigDecimal strength,
                     @Param("doseUnit") String doseUnit,
                     @Param("maxDailyDose") BigDecimal maxDailyDose,
                     @Param("maxDays") Integer maxDays,
                     @Param("allergen") String allergen,
                     @Param("antibioticLevel") String antibioticLevel);
}
