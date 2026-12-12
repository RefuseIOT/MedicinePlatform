package com.medicine.platform.consultation.infrastructure;

import java.time.LocalDateTime;
import java.util.List;

import com.medicine.platform.consultation.domain.ConsultationOrder;
import com.medicine.platform.consultation.domain.OrderStatus;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * consultation_order 的 MyBatis Mapper。字段名依赖下划线转驼峰自动映射，
 * status/refund_status 由 MyBatis 默认 EnumTypeHandler 按枚举名读写。
 */
@Mapper
public interface ConsultationOrderMapper {

    /**
     * 按主键查询订单。
     */
    @Select("""
            SELECT id, order_no, patient_id, doctor_id,
                   (SELECT name FROM sys_user WHERE id = patient_id) AS patientName,
                   (SELECT name FROM sys_user WHERE id = doctor_id) AS doctorName,
                   illness_description, consultation_fee,
                   status, paid_at, accepted_at, completed_at, cancel_reason, refund_status,
                   no_prescription, version, created_at, updated_at
            FROM consultation_order
            WHERE id = #{id}
            """)
    ConsultationOrder findById(Long id);

    /**
     * 按主键与患者查询订单（归属校验进 SQL）。
     */
    @Select("""
            <script>
            SELECT id, order_no, patient_id, doctor_id,
                   (SELECT name FROM sys_user WHERE id = patient_id) AS patientName,
                   (SELECT name FROM sys_user WHERE id = doctor_id) AS doctorName,
                   illness_description, consultation_fee,
                   status, paid_at, accepted_at, completed_at, cancel_reason, refund_status,
                   no_prescription, version, created_at, updated_at
            FROM consultation_order
            WHERE id = #{id} AND patient_id = #{patientId}
            <if test="forUpdate">FOR UPDATE</if>
            </script>
            """)
    ConsultationOrder findByIdAndPatientId(@Param("id") Long id, @Param("patientId") Long patientId,
                                              @Param("forUpdate") boolean forUpdate);

    /**
     * 按主键与医生查询订单（归属校验进 SQL）。
     */
    @Select("""
            <script>
            SELECT id, order_no, patient_id, doctor_id,
                   (SELECT name FROM sys_user WHERE id = patient_id) AS patientName,
                   (SELECT name FROM sys_user WHERE id = doctor_id) AS doctorName,
                   illness_description, consultation_fee,
                   status, paid_at, accepted_at, completed_at, cancel_reason, refund_status,
                   no_prescription, version, created_at, updated_at
            FROM consultation_order
            WHERE id = #{id} AND doctor_id = #{doctorId}
            <if test="forUpdate">FOR UPDATE</if>
            </script>
            """)
    ConsultationOrder findByIdAndDoctorId(@Param("id") Long id, @Param("doctorId") Long doctorId,
                                              @Param("forUpdate") boolean forUpdate);

    /**
     * 插入订单并回填自增主键。
     */
    @Insert("""
            INSERT INTO consultation_order
                (order_no, patient_id, doctor_id, illness_description, consultation_fee,
                 status, paid_at, accepted_at, completed_at, cancel_reason, refund_status,
                 no_prescription, version, created_at, updated_at)
            VALUES
                (#{orderNo}, #{patientId}, #{doctorId}, #{illnessDescription}, #{consultationFee},
                 #{status}, #{paidAt}, #{acceptedAt}, #{completedAt}, #{cancelReason}, #{refundStatus},
                 #{noPrescription}, #{version}, #{createdAt}, #{updatedAt})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(ConsultationOrder order);

    /**
     * 按主键 + 迁移前状态 + 迁移前版本条件更新，返回影响行数。
     */
    @Update("""
            UPDATE consultation_order
            SET status = #{order.status},
                paid_at = #{order.paidAt},
                accepted_at = #{order.acceptedAt},
                completed_at = #{order.completedAt},
                cancel_reason = #{order.cancelReason},
                refund_status = #{order.refundStatus},
                no_prescription = #{order.noPrescription},
                version = #{order.version},
                updated_at = #{order.updatedAt}
            WHERE id = #{order.id}
              AND status = #{expectedStatus}
              AND version = #{expectedVersion}
            """)
    int updateWithVersion(@Param("order") ConsultationOrder order,
                          @Param("expectedStatus") OrderStatus expectedStatus,
                          @Param("expectedVersion") int expectedVersion);

    /**
     * 查询某状态下创建/支付时间早于阈值的订单，用于超时取消。
     */
    @Select("""
            SELECT id, order_no, patient_id, doctor_id,
                   (SELECT name FROM sys_user WHERE id = patient_id) AS patientName,
                   (SELECT name FROM sys_user WHERE id = doctor_id) AS doctorName,
                   illness_description, consultation_fee,
                   status, paid_at, accepted_at, completed_at, cancel_reason, refund_status,
                   no_prescription, version, created_at, updated_at
            FROM consultation_order
            WHERE status = #{status}
              AND CASE WHEN #{status} = 'PENDING_PAYMENT' THEN created_at
                       ELSE paid_at END < #{before}
            ORDER BY id
            LIMIT #{limit}
            """)
    List<ConsultationOrder> findForTimeout(@Param("status") OrderStatus status,
                                           @Param("before") LocalDateTime before,
                                           @Param("limit") int limit);

    /**
     * 按归属与状态分页查询订单，created_at 倒序。
     */
    @Select("""
            SELECT id, order_no, patient_id, doctor_id,
                   (SELECT name FROM sys_user WHERE id = patient_id) AS patientName,
                   (SELECT name FROM sys_user WHERE id = doctor_id) AS doctorName,
                   illness_description, consultation_fee,
                   status, paid_at, accepted_at, completed_at, cancel_reason, refund_status,
                   no_prescription, version, created_at, updated_at
            FROM consultation_order
            WHERE (#{patientId} IS NULL OR patient_id = #{patientId})
              AND (#{doctorId} IS NULL OR doctor_id = #{doctorId})
              AND (#{status} IS NULL OR status = #{status})
            ORDER BY created_at DESC, id DESC
            LIMIT #{limit} OFFSET #{offset}
            """)
    List<ConsultationOrder> listOrders(@Param("patientId") Long patientId,
                                       @Param("doctorId") Long doctorId,
                                       @Param("status") OrderStatus status,
                                       @Param("offset") int offset,
                                       @Param("limit") int limit);

    /**
     * 统计满足归属与状态条件的订单总数。
     */
    @Select("""
            SELECT COUNT(*)
            FROM consultation_order
            WHERE (#{patientId} IS NULL OR patient_id = #{patientId})
              AND (#{doctorId} IS NULL OR doctor_id = #{doctorId})
              AND (#{status} IS NULL OR status = #{status})
            """)
    long countOrders(@Param("patientId") Long patientId,
                     @Param("doctorId") Long doctorId,
                     @Param("status") OrderStatus status);

    /**
     * 按主键与归属查询单个订单。
     */
    @Select("""
            SELECT id, order_no, patient_id, doctor_id,
                   (SELECT name FROM sys_user WHERE id = patient_id) AS patientName,
                   (SELECT name FROM sys_user WHERE id = doctor_id) AS doctorName,
                   illness_description, consultation_fee,
                   status, paid_at, accepted_at, completed_at, cancel_reason, refund_status,
                   no_prescription, version, created_at, updated_at
            FROM consultation_order
            WHERE id = #{id}
              AND (#{patientId} IS NULL OR patient_id = #{patientId})
              AND (#{doctorId} IS NULL OR doctor_id = #{doctorId})
            """)
    ConsultationOrder findOrder(@Param("id") Long id,
                                @Param("patientId") Long patientId,
                                @Param("doctorId") Long doctorId);
}
