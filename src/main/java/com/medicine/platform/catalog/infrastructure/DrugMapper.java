package com.medicine.platform.catalog.infrastructure;

import java.util.Collection;
import java.util.List;

import com.medicine.platform.catalog.domain.Drug;
import com.medicine.platform.catalog.domain.DrugStatus;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * drug 的 MyBatis Mapper。列名 snake_case 与字段 camelCase 由 mybatis 配置自动映射，
 * status 由默认 EnumTypeHandler 按枚举名读写。
 */
@Mapper
public interface DrugMapper {

    @Select("""
            SELECT id, code, name, specification, unit_price, prescription_required,
                   status, version, created_at, updated_at, strength, dose_unit
            FROM drug
            WHERE id = #{id}
            LIMIT 1
            """)
    Drug findById(Long id);

    @Select("""
            SELECT id, code, name, specification, unit_price, prescription_required,
                   status, version, created_at, updated_at, strength, dose_unit
            FROM drug
            WHERE code = #{code}
            LIMIT 1
            """)
    Drug findByCode(String code);

    @Select("""
            <script>
            SELECT id, code, name, specification, unit_price, prescription_required,
                   status, version, created_at, updated_at, strength, dose_unit
            FROM drug
            WHERE status = 'ENABLED'
              AND id IN
              <foreach collection="ids" item="id" open="(" separator="," close=")">
                #{id}
              </foreach>
            </script>
            """)
    List<Drug> findEnabledByIds(@Param("ids") Collection<Long> ids);

    @Insert("""
            INSERT INTO drug
                (code, name, specification, unit_price, prescription_required,
                 status, version, created_at, updated_at)
            VALUES
                (#{code}, #{name}, #{specification}, #{unitPrice}, #{prescriptionRequired},
                 #{status}, #{version}, #{createdAt}, #{updatedAt})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(Drug drug);

    @Update("""
            UPDATE drug
            SET name = #{drug.name},
                specification = #{drug.specification},
                unit_price = #{drug.unitPrice},
                prescription_required = #{drug.prescriptionRequired},
                status = #{drug.status},
                version = #{drug.version},
                updated_at = #{drug.updatedAt}
            WHERE id = #{drug.id}
              AND version = #{expectedVersion}
            """)
    int updateWithVersion(@Param("drug") Drug drug, @Param("expectedVersion") int expectedVersion);

    @Select("""
            SELECT id, code, name, specification, unit_price, prescription_required,
                   status, version, created_at, updated_at, strength, dose_unit
            FROM drug
            WHERE (#{keyword} IS NULL OR name LIKE CONCAT('%', #{keyword}, '%')
                   OR code LIKE CONCAT('%', #{keyword}, '%'))
              AND (#{status} IS NULL OR status = #{status})
            ORDER BY id DESC
            LIMIT #{limit} OFFSET #{offset}
            """)
    List<Drug> listDrugs(@Param("keyword") String keyword,
                         @Param("status") DrugStatus status,
                         @Param("offset") int offset,
                         @Param("limit") int limit);

    @Select("""
            SELECT COUNT(*)
            FROM drug
            WHERE (#{keyword} IS NULL OR name LIKE CONCAT('%', #{keyword}, '%')
                   OR code LIKE CONCAT('%', #{keyword}, '%'))
              AND (#{status} IS NULL OR status = #{status})
            """)
    long countDrugs(@Param("keyword") String keyword, @Param("status") DrugStatus status);
}
