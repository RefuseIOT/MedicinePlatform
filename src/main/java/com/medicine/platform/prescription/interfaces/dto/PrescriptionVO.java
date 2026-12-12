package com.medicine.platform.prescription.interfaces.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import com.medicine.platform.prescription.domain.Prescription;
import com.medicine.platform.prescription.domain.PrescriptionStatus;

/**
 * 处方视图对象。Long 与 BigDecimal 由全局 Jackson 配置序列化为字符串。
 */
public record PrescriptionVO(Long id, String prescriptionNo, Long orderId, Long doctorId,
                             Long patientId, String doctorName, String patientName, String patientPhoneSuffix,
                             String diagnosis, PrescriptionStatus status,
                             String rejectReason, String cancelReason, LocalDateTime submittedAt,
                             LocalDateTime validUntil, LocalDateTime dispensedAt, int version,
                             LocalDateTime createdAt, LocalDateTime updatedAt,
                             BigDecimal totalAmount, List<PrescriptionItemVO> items) {

    /**
     * 由处方聚合构建视图对象。
     */
    public static PrescriptionVO from(Prescription prescription) {
        return from(prescription, false);
    }

    public static PrescriptionVO from(Prescription prescription, boolean includePhoneSuffix) {
        List<PrescriptionItemVO> items = prescription.getItems().stream()
                .map(PrescriptionItemVO::from)
                .toList();
        return new PrescriptionVO(
                prescription.getId(),
                prescription.getPrescriptionNo(),
                prescription.getOrderId(),
                prescription.getDoctorId(),
                prescription.getPatientId(),
                prescription.getDoctorName(),
                prescription.getPatientName(),
                includePhoneSuffix ? prescription.getPatientPhoneSuffix() : null,
                prescription.getDiagnosis(),
                prescription.getStatus(),
                prescription.getRejectReason(),
                prescription.getCancelReason(),
                prescription.getSubmittedAt(),
                prescription.getValidUntil(),
                prescription.getDispensedAt(),
                prescription.getVersion(),
                prescription.getCreatedAt(),
                prescription.getUpdatedAt(),
                prescription.totalAmount(),
                items);
    }
}
