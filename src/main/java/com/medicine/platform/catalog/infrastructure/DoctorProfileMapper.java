package com.medicine.platform.catalog.infrastructure;

import java.util.List;

import com.medicine.platform.catalog.domain.Doctor;
import com.medicine.platform.catalog.domain.DoctorDetail;
import com.medicine.platform.catalog.domain.DoctorProfile;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * doctor_profile 的 MyBatis Mapper。医生目录联表 sys_user（姓名）与 department（科室名）；
 * 档案按主键/科室查询与写入。
 */
@Mapper
public interface DoctorProfileMapper {

    @Select("""
            SELECT user_id, department_id, title, specialty, consultation_fee, introduction,
                   online_status AS online, version, created_at, updated_at
            FROM doctor_profile
            WHERE user_id = #{userId}
            LIMIT 1
            """)
    DoctorProfile findByUserId(Long userId);

    @Select("""
            SELECT user_id, department_id, title, specialty, consultation_fee, introduction,
                   online_status AS online, version, created_at, updated_at
            FROM doctor_profile
            WHERE department_id = #{departmentId}
            ORDER BY user_id
            """)
    List<DoctorProfile> findByDepartmentId(Long departmentId);

    @Select("""
            SELECT u.id                AS id,
                   u.name              AS name,
                   dp.department_id    AS departmentId,
                   d.name              AS departmentName,
                   dp.title            AS title,
                   dp.specialty        AS specialty,
                   dp.introduction     AS introduction,
                   dp.consultation_fee AS consultationFee,
                   dp.online_status    AS online,
                   CAST(NULL AS DECIMAL(3,2)) AS ratingAverage,
                   0 AS ratingCount
            FROM doctor_profile dp
            JOIN sys_user u ON u.id = dp.user_id
            JOIN department d ON d.id = dp.department_id
            WHERE dp.user_id = #{userId}
              AND u.role = 'DOCTOR'
              AND u.status = 'ACTIVE'
            LIMIT 1
            """)
    DoctorDetail findDoctorDetail(Long userId);

    @Insert("""
            INSERT INTO doctor_profile
                (user_id, department_id, title, specialty, consultation_fee, introduction,
                 online_status, version, created_at, updated_at)
            VALUES
                (#{userId}, #{departmentId}, #{title}, #{specialty}, #{consultationFee},
                 #{introduction}, #{online}, #{version}, #{createdAt}, #{updatedAt})
            """)
    int insert(DoctorProfile profile);

    @Update("""
            UPDATE doctor_profile
            SET department_id = #{profile.departmentId},
                title = #{profile.title},
                specialty = #{profile.specialty},
                consultation_fee = #{profile.consultationFee},
                introduction = #{profile.introduction},
                online_status = #{profile.online},
                version = #{profile.version},
                updated_at = #{profile.updatedAt}
            WHERE user_id = #{profile.userId}
              AND version = #{expectedVersion}
            """)
    int updateWithVersion(@Param("profile") DoctorProfile profile,
                          @Param("expectedVersion") int expectedVersion);

    @Select("""
            SELECT u.id                AS id,
                   u.name              AS name,
                   dp.department_id    AS departmentId,
                   d.name              AS departmentName,
                   dp.title            AS title,
                   dp.specialty        AS specialty,
                   dp.consultation_fee AS consultationFee,
                   dp.online_status    AS online,
                   CAST(NULL AS DECIMAL(3,2)) AS ratingAverage,
                   0 AS ratingCount
            FROM doctor_profile dp
            JOIN sys_user u ON u.id = dp.user_id
            JOIN department d ON d.id = dp.department_id
            WHERE (#{departmentId} IS NULL OR dp.department_id = #{departmentId})
            ORDER BY dp.user_id
            LIMIT #{limit} OFFSET #{offset}
            """)
    List<Doctor> findDoctors(@Param("departmentId") Long departmentId,
                             @Param("offset") int offset,
                             @Param("limit") int limit);

    @Select("""
            SELECT COUNT(*)
            FROM doctor_profile dp
            WHERE (#{departmentId} IS NULL OR dp.department_id = #{departmentId})
            """)
    long countDoctors(@Param("departmentId") Long departmentId);
}
