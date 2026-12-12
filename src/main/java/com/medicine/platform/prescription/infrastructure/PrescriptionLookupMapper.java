package com.medicine.platform.prescription.infrastructure;

import java.time.LocalDateTime;
import java.util.List;

import com.medicine.platform.consultation.application.PrescriptionCompletionStatus.PrescriptionSummary;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface PrescriptionLookupMapper {

    @Select("""
            SELECT CAST(id AS CHAR) AS id, status, reject_reason, dispensed_at
            FROM prescription
            WHERE order_id = #{orderId}
              AND (status IN ('DRAFT', 'PENDING_REVIEW', 'REJECTED', 'DISPENSED')
                   OR (status = 'PENDING_DISPENSING' AND valid_until >= #{now}))
            ORDER BY updated_at DESC, id DESC
            """)
    List<PrescriptionSummary> findForCompletion(@Param("orderId") Long orderId,
                                                @Param("now") LocalDateTime now);
}
