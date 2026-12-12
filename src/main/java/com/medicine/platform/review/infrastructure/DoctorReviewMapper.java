package com.medicine.platform.review.infrastructure;

import java.util.Collection;
import java.util.List;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * doctor_review 的 MyBatis Mapper。
 */
@Mapper
public interface DoctorReviewMapper {

    @Insert("""
            INSERT INTO doctor_review
                (order_id, patient_id, doctor_id, rating, dimensions, tags, comment,
                 anonymous, status, created_at, updated_at)
            VALUES
                (#{orderId}, #{patientId}, #{doctorId}, #{rating}, #{dimensionsJson}, #{tagsJson},
                 #{comment}, #{anonymous}, #{status}, #{createdAt}, #{updatedAt})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(DoctorReviewRow row);

    @Select("""
            SELECT id, order_id, patient_id, doctor_id, rating,
                   dimensions AS dimensions_json, tags AS tags_json, comment,
                   anonymous, status, created_at, updated_at
            FROM doctor_review
            WHERE id = #{id}
            LIMIT 1
            """)
    DoctorReviewRow findById(Long id);

    @Select("""
            SELECT id, order_id, patient_id, doctor_id, rating,
                   dimensions AS dimensions_json, tags AS tags_json, comment,
                   anonymous, status, created_at, updated_at
            FROM doctor_review
            WHERE order_id = #{orderId}
            LIMIT 1
            """)
    DoctorReviewRow findByOrderId(Long orderId);

    @Select("""
            SELECT id, order_id, patient_id, doctor_id, rating,
                   dimensions AS dimensions_json, tags AS tags_json, comment,
                   anonymous, status, created_at, updated_at
            FROM doctor_review
            WHERE doctor_id = #{doctorId} AND status = 'VISIBLE'
            ORDER BY created_at DESC, id DESC
            LIMIT #{limit} OFFSET #{offset}
            """)
    List<DoctorReviewRow> findByDoctorId(@Param("doctorId") Long doctorId,
                                         @Param("offset") int offset,
                                         @Param("limit") int limit);

    @Select("""
            SELECT COUNT(*)
            FROM doctor_review
            WHERE doctor_id = #{doctorId} AND status = 'VISIBLE'
            """)
    long countByDoctorId(Long doctorId);

    @Select("""
            SELECT doctor_id, COALESCE(AVG(rating), 0) AS average, COUNT(*) AS review_count
            FROM doctor_review
            WHERE doctor_id = #{doctorId} AND status = 'VISIBLE'
            GROUP BY doctor_id
            """)
    RatingSummaryRow summarize(Long doctorId);

    @Select("""
            <script>
            SELECT doctor_id, COALESCE(AVG(rating), 0) AS average, COUNT(*) AS review_count
            FROM doctor_review
            WHERE status = 'VISIBLE'
              AND doctor_id IN
              <foreach collection="doctorIds" item="id" open="(" separator="," close=")">
                #{id}
              </foreach>
            GROUP BY doctor_id
            </script>
            """)
    List<RatingSummaryRow> summarizeAll(@Param("doctorIds") Collection<Long> doctorIds);

    @Update("""
            UPDATE doctor_review
            SET status = #{status}, updated_at = CURRENT_TIMESTAMP(3)
            WHERE id = #{id}
            """)
    int updateStatus(@Param("id") Long id, @Param("status") String status);
}
