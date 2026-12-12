package com.medicine.platform.prescription.infrastructure;

import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import com.medicine.platform.prescription.domain.Prescription;
import com.medicine.platform.prescription.domain.PrescriptionItem;
import com.medicine.platform.prescription.domain.PrescriptionStatus;

/**
 * prescription / prescription_item 的 MyBatis Mapper。status 由默认 EnumTypeHandler
 * 按枚举名读写；明细通过 prescription_id 关联，由仓储实现组装为聚合。
 */
@Mapper
public interface PrescriptionMapper {

    @Select("""
            SELECT id, prescription_no, order_id, doctor_id, patient_id,
                   (SELECT name FROM sys_user WHERE id = patient_id) AS patientName,
                   (SELECT RIGHT(phone, 4) FROM sys_user WHERE id = patient_id) AS patientPhoneSuffix,
                   (SELECT name FROM sys_user WHERE id = doctor_id) AS doctorName,
                   diagnosis,
                   status, reject_reason, cancel_reason, submitted_at, valid_until,
                   dispensed_at, version, created_at, updated_at
            FROM prescription
            WHERE id = #{id}
            LIMIT 1
            """)
    Prescription findById(Long id);

    @Select("""
            SELECT id, prescription_no, order_id, doctor_id, patient_id,
                   (SELECT name FROM sys_user WHERE id = patient_id) AS patientName,
                   (SELECT name FROM sys_user WHERE id = doctor_id) AS doctorName,
                   diagnosis,
                   status, reject_reason, cancel_reason, submitted_at, valid_until,
                   dispensed_at, version, created_at, updated_at
            FROM prescription
            WHERE id = #{id} AND doctor_id = #{doctorId}
            LIMIT 1
            """)
    Prescription findByIdAndDoctorId(@Param("id") Long id, @Param("doctorId") Long doctorId);

    @Select("""
            SELECT id, prescription_no, order_id, doctor_id, patient_id,
                   (SELECT name FROM sys_user WHERE id = patient_id) AS patientName,
                   (SELECT name FROM sys_user WHERE id = doctor_id) AS doctorName,
                   diagnosis,
                   status, reject_reason, cancel_reason, submitted_at, valid_until,
                   dispensed_at, version, created_at, updated_at
            FROM prescription
            WHERE id = #{id} AND patient_id = #{patientId}
            LIMIT 1
            """)
    Prescription findByIdAndPatientId(@Param("id") Long id, @Param("patientId") Long patientId);

    @Select("""
            SELECT id, prescription_no, order_id, doctor_id, patient_id,
                   (SELECT name FROM sys_user WHERE id = patient_id) AS patientName,
                   (SELECT name FROM sys_user WHERE id = doctor_id) AS doctorName,
                   diagnosis,
                   status, reject_reason, cancel_reason, submitted_at, valid_until,
                   dispensed_at, version, created_at, updated_at
            FROM prescription
            WHERE order_id = #{orderId} AND patient_id = #{patientId}
            ORDER BY id DESC
            LIMIT 1
            """)
    Prescription findByOrderIdAndPatientId(@Param("orderId") Long orderId,
                                           @Param("patientId") Long patientId);

    @Select("""
            SELECT id, prescription_no, order_id, doctor_id, patient_id,
                   (SELECT name FROM sys_user WHERE id = patient_id) AS patientName,
                   (SELECT name FROM sys_user WHERE id = doctor_id) AS doctorName,
                   diagnosis,
                   status, reject_reason, cancel_reason, submitted_at, valid_until,
                   dispensed_at, version, created_at, updated_at
            FROM prescription
            WHERE order_id = #{orderId} AND doctor_id = #{doctorId}
            ORDER BY id DESC
            LIMIT 1
            """)
    Prescription findByOrderIdAndDoctorId(@Param("orderId") Long orderId,
                                          @Param("doctorId") Long doctorId);

    @Select("""
            SELECT id, drug_id, drug_name_snapshot, specification_snapshot,
                   unit_price_snapshot, quantity, dosage, days, sort_no,
                   single_dose, dose_unit, frequency_per_day
            FROM prescription_item
            WHERE prescription_id = #{prescriptionId}
            ORDER BY sort_no ASC, id ASC
            """)
    List<PrescriptionItem> findItemsByPrescriptionId(Long prescriptionId);

    @Insert("""
            INSERT INTO prescription
                (prescription_no, order_id, doctor_id, patient_id, diagnosis, status,
                 reject_reason, cancel_reason, submitted_at, valid_until, dispensed_at,
                 version, created_at, updated_at)
            VALUES
                (#{prescriptionNo}, #{orderId}, #{doctorId}, #{patientId}, #{diagnosis}, #{status},
                 #{rejectReason}, #{cancelReason}, #{submittedAt}, #{validUntil}, #{dispensedAt},
                 #{version}, #{createdAt}, #{updatedAt})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(Prescription prescription);

    @Insert("""
            INSERT INTO prescription_item
                (prescription_id, drug_id, drug_name_snapshot, specification_snapshot,
                 unit_price_snapshot, quantity, dosage, days, sort_no,
                 single_dose, dose_unit, frequency_per_day)
            VALUES
                (#{prescriptionId}, #{item.drugId}, #{item.drugNameSnapshot}, #{item.specificationSnapshot},
                 #{item.unitPriceSnapshot}, #{item.quantity}, #{item.dosage}, #{item.days}, #{item.sortNo},
                 #{item.singleDose}, #{item.doseUnit}, #{item.frequencyPerDay})
            """)
    int insertItem(@Param("prescriptionId") Long prescriptionId, @Param("item") PrescriptionItem item);

    @Update("""
            UPDATE prescription
            SET diagnosis = #{prescription.diagnosis},
                status = #{prescription.status},
                reject_reason = #{prescription.rejectReason},
                cancel_reason = #{prescription.cancelReason},
                submitted_at = #{prescription.submittedAt},
                valid_until = #{prescription.validUntil},
                dispensed_at = #{prescription.dispensedAt},
                version = #{prescription.version},
                updated_at = #{prescription.updatedAt}
            WHERE id = #{prescription.id}
              AND status = #{expectedStatus}
              AND version = #{expectedVersion}
            """)
    int updateWithVersion(@Param("prescription") Prescription prescription,
                          @Param("expectedStatus") PrescriptionStatus expectedStatus,
                          @Param("expectedVersion") int expectedVersion);

    @Delete("""
            DELETE FROM prescription_item
            WHERE prescription_id = #{prescriptionId}
            """)
    int deleteItemsByPrescriptionId(Long prescriptionId);

    @Select("""
            SELECT id, prescription_no, order_id, doctor_id, patient_id,
                   (SELECT name FROM sys_user WHERE id = patient_id) AS patientName,
                   (SELECT name FROM sys_user WHERE id = doctor_id) AS doctorName,
                   diagnosis,
                   status, reject_reason, cancel_reason, submitted_at, valid_until,
                   dispensed_at, version, created_at, updated_at
            FROM prescription
            WHERE status = #{status}
            ORDER BY submitted_at ASC, id ASC
            LIMIT #{limit} OFFSET #{offset}
            """)
    List<Prescription> findByStatus(@Param("status") PrescriptionStatus status,
                                    @Param("limit") int limit,
                                    @Param("offset") int offset);

    /**
     * 医生本人的处方列表：按患者姓名 / 状态 / 订单筛选，更新时间倒序。
     *
     * <p>医生不再需要记住处方 ID：进入处方管理页即可用患者姓名找到草稿、驳回单与待审核处方。</p>
     */
    @Select("""
            <script>
            SELECT id, prescription_no, order_id, doctor_id, patient_id,
                   (SELECT name FROM sys_user WHERE id = patient_id) AS patientName,
                   (SELECT name FROM sys_user WHERE id = doctor_id) AS doctorName,
                   diagnosis,
                   status, reject_reason, cancel_reason, submitted_at, valid_until,
                   dispensed_at, version, created_at, updated_at
            FROM prescription
            WHERE doctor_id = #{doctorId}
            <if test="status != null"> AND status = #{status} </if>
            <if test="orderId != null"> AND order_id = #{orderId} </if>
            <if test="patientName != null and patientName != ''">
              AND EXISTS (
                  SELECT 1 FROM sys_user u
                  WHERE u.id = prescription.patient_id
                    AND u.name LIKE CONCAT('%', #{patientName}, '%')
              )
            </if>
            ORDER BY updated_at DESC, id DESC
            LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<Prescription> findByDoctorId(@Param("doctorId") Long doctorId,
                                      @Param("status") PrescriptionStatus status,
                                      @Param("patientName") String patientName,
                                      @Param("orderId") Long orderId,
                                      @Param("limit") int limit,
                                      @Param("offset") int offset);

    @Select("""
            <script>
            SELECT COUNT(*)
            FROM prescription
            WHERE doctor_id = #{doctorId}
            <if test="status != null"> AND status = #{status} </if>
            <if test="orderId != null"> AND order_id = #{orderId} </if>
            <if test="patientName != null and patientName != ''">
              AND EXISTS (
                  SELECT 1 FROM sys_user u
                  WHERE u.id = prescription.patient_id
                    AND u.name LIKE CONCAT('%', #{patientName}, '%')
              )
            </if>
            </script>
            """)
    long countByDoctorId(@Param("doctorId") Long doctorId,
                         @Param("status") PrescriptionStatus status,
                         @Param("patientName") String patientName,
                         @Param("orderId") Long orderId);

    @Select("""
            SELECT COUNT(*)
            FROM prescription
            WHERE status = #{status}
            """)
    long countByStatus(@Param("status") PrescriptionStatus status);

    @Select("""
            SELECT id, prescription_no, order_id, doctor_id, patient_id,
                   (SELECT name FROM sys_user WHERE id = patient_id) AS patientName,
                   (SELECT name FROM sys_user WHERE id = doctor_id) AS doctorName,
                   diagnosis,
                   status, reject_reason, cancel_reason, submitted_at, valid_until,
                   dispensed_at, version, created_at, updated_at
            FROM prescription
            WHERE status = 'PENDING_DISPENSING'
              AND valid_until < #{before}
            ORDER BY valid_until ASC, id ASC
            LIMIT #{limit}
            """)
    List<Prescription> findExpired(@Param("before") LocalDateTime before, @Param("limit") int limit);
}
