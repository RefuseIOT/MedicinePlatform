package com.medicine.platform.prescription.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.medicine.platform.catalog.domain.DrugRepository;
import com.medicine.platform.common.audit.AuditPort;
import com.medicine.platform.common.audit.OperationLog;
import com.medicine.platform.common.exception.BizException;
import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.common.security.Role;
import com.medicine.platform.consultation.domain.OrderRepository;
import com.medicine.platform.prescription.domain.Prescription;
import com.medicine.platform.prescription.domain.PrescriptionFlowRecord;
import com.medicine.platform.prescription.domain.PrescriptionFlowRecordRepository;
import com.medicine.platform.prescription.domain.PrescriptionItem;
import com.medicine.platform.prescription.domain.PrescriptionRepository;
import com.medicine.platform.prescription.domain.PrescriptionRisk;
import com.medicine.platform.prescription.domain.PrescriptionStatus;
import com.medicine.platform.prescription.domain.RiskLevel;

/**
 * 药师审方应用服务测试（Mockito，不起 Spring）。
 */
@ExtendWith(MockitoExtension.class)
class PrescriptionReviewAppServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 8, 10, 0);
    private static final String REJECT_REASON = "用药剂量与诊断不符，请重新评估后再开具。";

    @Mock
    private PrescriptionRepository prescriptionRepository;
    @Mock
    private PrescriptionFlowRecordRepository flowRecordRepository;
    @Mock
    private OrderRepository orderRepository;
    @Mock
    private DrugRepository drugRepository;
    @Mock
    private AuditPort auditPort;
    @Mock
    private PrescriptionRiskService prescriptionRiskService;
    @Mock
    private DrugSafetyPort drugSafetyPort;

    private PrescriptionAppService appService;

    @BeforeEach
    void setUp() {
        appService = new PrescriptionAppService(
                prescriptionRepository, flowRecordRepository, orderRepository, drugRepository,
                auditPort, prescriptionRiskService, drugSafetyPort);
        lenient().when(prescriptionRiskService.analyze(any())).thenReturn(java.util.List.of());
    }

    @Test
    void approveRequiresReasonWhenRedRiskPresent() {
        Prescription pending = pendingReviewPrescription();
        when(prescriptionRepository.findAggregateById(1L)).thenReturn(Optional.of(pending));
        when(prescriptionRiskService.analyze(pending)).thenReturn(List.of(
                new PrescriptionRisk("DOSE_DAILY_EXCEEDED", RiskLevel.RED, "每日剂量超限")));

        BizException exception = catchThrowableOfType(
                () -> appService.approve(pharmacist(), 1L, 1, null), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40001);
        assertThat(exception.getMessage()).contains("放行依据");
        verify(prescriptionRepository, never()).updateWithVersion(any(), any(), anyInt());
    }

    @Test
    void approveSucceeds() {
        Prescription pending = pendingReviewPrescription();
        when(prescriptionRepository.findAggregateById(1L)).thenReturn(Optional.of(pending));
        when(prescriptionRepository.updateWithVersion(pending, PrescriptionStatus.PENDING_REVIEW, 1))
                .thenReturn(true);

        Prescription result = appService.approve(pharmacist(), 1L, 1, null);

        assertThat(result.getStatus()).isEqualTo(PrescriptionStatus.PENDING_DISPENSING);
        assertThat(result.getVersion()).isEqualTo(2);
        assertThat(result.getValidUntil()).isNotNull();
        verify(prescriptionRepository).updateWithVersion(pending, PrescriptionStatus.PENDING_REVIEW, 1);
        verify(flowRecordRepository).append(any(PrescriptionFlowRecord.class));
    }

    @Test
    void approveRecordsAuditLog() {
        Prescription pending = pendingReviewPrescription();
        when(prescriptionRepository.findAggregateById(1L)).thenReturn(Optional.of(pending));
        when(prescriptionRepository.updateWithVersion(pending, PrescriptionStatus.PENDING_REVIEW, 1))
                .thenReturn(true);

        appService.approve(pharmacist(), 1L, 1, null);

        ArgumentCaptor<OperationLog> captor = ArgumentCaptor.forClass(OperationLog.class);
        verify(auditPort).record(captor.capture());
        OperationLog log = captor.getValue();
        assertThat(log.action()).isEqualTo("PRESCRIPTION_APPROVE");
        assertThat(log.targetType()).isEqualTo("PRESCRIPTION");
        assertThat(log.targetId()).isEqualTo(1L);
        assertThat(log.actorRole()).isEqualTo("PHARMACIST");
        assertThat(log.detail().get("from")).isEqualTo("PENDING_REVIEW");
        assertThat(log.detail().get("to")).isEqualTo("PENDING_DISPENSING");
    }

    @Test
    void approveThrowsForbiddenForNonPharmacist() {
        BizException exception = catchThrowableOfType(
                () -> appService.approve(doctor(), 1L, 1, null), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40301);
        verify(prescriptionRepository, never()).findAggregateById(anyLong());
    }

    @Test
    void approveThrowsConflictWhenNotPendingReview() {
        Prescription draft = draftPrescription();
        when(prescriptionRepository.findAggregateById(1L)).thenReturn(Optional.of(draft));

        BizException exception = catchThrowableOfType(
                () -> appService.approve(pharmacist(), 1L, 0, null), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40901);
        verify(prescriptionRepository, never()).updateWithVersion(any(), any(), anyInt());
        verify(flowRecordRepository, never()).append(any());
    }

    @Test
    void approveThrowsVersionConflictWhenUpdateAffectsZeroRows() {
        Prescription pending = pendingReviewPrescription();
        when(prescriptionRepository.findAggregateById(1L)).thenReturn(Optional.of(pending));
        when(prescriptionRepository.updateWithVersion(pending, PrescriptionStatus.PENDING_REVIEW, 1))
                .thenReturn(false);

        BizException exception = catchThrowableOfType(
                () -> appService.approve(pharmacist(), 1L, 1, null), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40902);
        verify(flowRecordRepository, never()).append(any());
    }

    @Test
    void approveThrowsNotFound() {
        when(prescriptionRepository.findAggregateById(99L)).thenReturn(Optional.empty());

        BizException exception = catchThrowableOfType(
                () -> appService.approve(pharmacist(), 99L, 0, null), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40401);
    }

    @Test
    void rejectSucceeds() {
        Prescription pending = pendingReviewPrescription();
        when(prescriptionRepository.findAggregateById(1L)).thenReturn(Optional.of(pending));
        when(prescriptionRepository.updateWithVersion(pending, PrescriptionStatus.PENDING_REVIEW, 1))
                .thenReturn(true);

        Prescription result = appService.reject(pharmacist(), 1L, 1, REJECT_REASON);

        assertThat(result.getStatus()).isEqualTo(PrescriptionStatus.REJECTED);
        assertThat(result.getRejectReason()).isEqualTo(REJECT_REASON);
        assertThat(result.getVersion()).isEqualTo(2);
        verify(prescriptionRepository).updateWithVersion(pending, PrescriptionStatus.PENDING_REVIEW, 1);
        verify(flowRecordRepository).append(any(PrescriptionFlowRecord.class));
    }

    @Test
    void rejectThrowsBadRequestWhenReasonTooShort() {
        BizException exception = catchThrowableOfType(
                () -> appService.reject(pharmacist(), 1L, 1, "理由不足"), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40001);
        verify(prescriptionRepository, never()).findAggregateById(anyLong());
    }

    @Test
    void rejectThrowsForbiddenForNonPharmacist() {
        BizException exception = catchThrowableOfType(
                () -> appService.reject(patient(), 1L, 1, REJECT_REASON), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40301);
        verify(prescriptionRepository, never()).findAggregateById(anyLong());
    }

    @Test
    void rejectThrowsConflictWhenNotPendingReview() {
        Prescription draft = draftPrescription();
        when(prescriptionRepository.findAggregateById(1L)).thenReturn(Optional.of(draft));

        BizException exception = catchThrowableOfType(
                () -> appService.reject(pharmacist(), 1L, 0, REJECT_REASON), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40901);
        verify(prescriptionRepository, never()).updateWithVersion(any(), any(), anyInt());
        verify(flowRecordRepository, never()).append(any());
    }

    @Test
    void rejectThrowsVersionConflictWhenUpdateAffectsZeroRows() {
        Prescription pending = pendingReviewPrescription();
        when(prescriptionRepository.findAggregateById(1L)).thenReturn(Optional.of(pending));
        when(prescriptionRepository.updateWithVersion(pending, PrescriptionStatus.PENDING_REVIEW, 1))
                .thenReturn(false);

        BizException exception = catchThrowableOfType(
                () -> appService.reject(pharmacist(), 1L, 1, REJECT_REASON), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40902);
        verify(flowRecordRepository, never()).append(any());
    }

    @Test
    void rejectThrowsNotFound() {
        when(prescriptionRepository.findAggregateById(99L)).thenReturn(Optional.empty());

        BizException exception = catchThrowableOfType(
                () -> appService.reject(pharmacist(), 99L, 0, REJECT_REASON), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40401);
    }

    @Test
    void dispenseSucceeds() {
        Prescription pending = pendingDispensingPrescription();
        when(prescriptionRepository.findAggregateById(1L)).thenReturn(Optional.of(pending));
        when(prescriptionRepository.updateWithVersion(pending, PrescriptionStatus.PENDING_DISPENSING, 1))
                .thenReturn(true);

        Prescription result = appService.dispense(pharmacist(), 1L, 1, "PH-2026-0001");

        assertThat(result.getStatus()).isEqualTo(PrescriptionStatus.DISPENSED);
        assertThat(result.getDispensedAt()).isNotNull();
        assertThat(result.getVersion()).isEqualTo(2);
        verify(prescriptionRepository).updateWithVersion(pending, PrescriptionStatus.PENDING_DISPENSING, 1);
        verify(flowRecordRepository).append(any(PrescriptionFlowRecord.class));
    }

    @Test
    void dispenseIsIdempotentWhenAlreadyDispensed() {
        Prescription dispensed = dispensedPrescription();
        when(prescriptionRepository.findAggregateById(1L)).thenReturn(Optional.of(dispensed));

        Prescription result = appService.dispense(pharmacist(), 1L, 1, "PH-2026-0001");

        assertThat(result.getStatus()).isEqualTo(PrescriptionStatus.DISPENSED);
        verify(prescriptionRepository, never()).updateWithVersion(any(), any(), anyInt());
        verify(flowRecordRepository, never()).append(any());
    }

    @Test
    void dispenseThrowsConflictWhenExpired() {
        Prescription expired = expiredPrescription();
        when(prescriptionRepository.findAggregateById(1L)).thenReturn(Optional.of(expired));

        BizException exception = catchThrowableOfType(
                () -> appService.dispense(pharmacist(), 1L, 1, "PH-2026-0001"), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40901);
        verify(prescriptionRepository, never()).updateWithVersion(any(), any(), anyInt());
        verify(flowRecordRepository, never()).append(any());
    }

    @Test
    void dispenseThrowsForbiddenForAdmin() {
        BizException exception = catchThrowableOfType(
                () -> appService.dispense(admin(), 1L, 1, "PH-2026-0001"), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40301);
        verify(prescriptionRepository, never()).findAggregateById(anyLong());
    }

    @Test
    void dispenseThrowsNotFound() {
        when(prescriptionRepository.findAggregateById(99L)).thenReturn(Optional.empty());

        BizException exception = catchThrowableOfType(
                () -> appService.dispense(pharmacist(), 99L, 0, null), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40401);
    }

    @Test
    void dispenseThrowsVersionConflictWhenUpdateAffectsZeroRows() {
        Prescription pending = pendingDispensingPrescription();
        when(prescriptionRepository.findAggregateById(1L)).thenReturn(Optional.of(pending));
        when(prescriptionRepository.updateWithVersion(pending, PrescriptionStatus.PENDING_DISPENSING, 1))
                .thenReturn(false);

        BizException exception = catchThrowableOfType(
                () -> appService.dispense(pharmacist(), 1L, 1, "PH-2026-0001"), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40902);
        verify(flowRecordRepository, never()).append(any());
    }

    private CurrentUser pharmacist() {
        return new CurrentUser(5L, Role.PHARMACIST, "药师");
    }

    private CurrentUser doctor() {
        return new CurrentUser(2L, Role.DOCTOR, "医生");
    }

    private CurrentUser patient() {
        return new CurrentUser(3L, Role.PATIENT, "患者");
    }

    private CurrentUser admin() {
        return new CurrentUser(6L, Role.ADMIN, "管理员");
    }

    private PrescriptionItem item() {
        return PrescriptionItem.reconstitute(null, 100L, "阿莫西林胶囊", "0.25g×24粒",
                new BigDecimal("18.50"), 2, "每日 3 次，每次 1 片", 3, 1);
    }

    private Prescription pendingReviewPrescription() {
        return Prescription.reconstitute(1L, "RX20261208100000", 10L, 2L, 3L, "上呼吸道感染",
                PrescriptionStatus.PENDING_REVIEW, null, null, NOW, null, null, 1, NOW, NOW,
                List.of(item()));
    }

    private Prescription draftPrescription() {
        return Prescription.reconstitute(1L, "RX20261208100000", 10L, 2L, 3L, "上呼吸道感染",
                PrescriptionStatus.DRAFT, null, null, null, null, null, 0, NOW, NOW,
                List.of(item()));
    }

    private Prescription pendingDispensingPrescription() {
        // 有效期必须相对“真实当前时间”设置；服务层核销使用 LocalDateTime.now()，
        // 固定 NOW.plusDays(3) 会在三天后变成过期数据，导致时间相关测试假失败。
        return Prescription.reconstitute(1L, "RX20261208100000", 10L, 2L, 3L, "上呼吸道感染",
                PrescriptionStatus.PENDING_DISPENSING, null, null, NOW, LocalDateTime.now().plusDays(3),
                null, 1, NOW, NOW, List.of(item()));
    }

    private Prescription dispensedPrescription() {
        return Prescription.reconstitute(1L, "RX20261208100000", 10L, 2L, 3L, "上呼吸道感染",
                PrescriptionStatus.DISPENSED, null, null, NOW, NOW.plusDays(3), NOW, 1,
                NOW, NOW, List.of(item()));
    }

    private Prescription expiredPrescription() {
        return Prescription.reconstitute(1L, "RX20261208100000", 10L, 2L, 3L, "上呼吸道感染",
                PrescriptionStatus.PENDING_DISPENSING, null, null, NOW, NOW.minusDays(1), null, 1,
                NOW, NOW, List.of(item()));
    }
}
