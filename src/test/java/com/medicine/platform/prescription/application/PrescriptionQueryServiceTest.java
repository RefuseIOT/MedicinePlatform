package com.medicine.platform.prescription.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.medicine.platform.common.api.PageResponse;
import com.medicine.platform.common.exception.BizException;
import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.common.security.Role;
import com.medicine.platform.prescription.domain.Prescription;
import com.medicine.platform.prescription.domain.PrescriptionAction;
import com.medicine.platform.prescription.domain.PrescriptionFlowRecord;
import com.medicine.platform.prescription.domain.PrescriptionFlowRecordRepository;
import com.medicine.platform.prescription.domain.PrescriptionItem;
import com.medicine.platform.prescription.domain.PrescriptionRepository;
import com.medicine.platform.prescription.domain.PrescriptionStatus;

/**
 * 处方查询应用服务测试（Mockito，不起 Spring）。
 */
@ExtendWith(MockitoExtension.class)
class PrescriptionQueryServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 8, 10, 0);

    @Mock
    private PrescriptionRepository prescriptionRepository;
    @Mock
    private PrescriptionQueuePort prescriptionQueuePort;
    @Mock
    private PrescriptionFlowRecordRepository flowRecordRepository;

    private PrescriptionQueryService queryService;

    @BeforeEach
    void setUp() {
        queryService = new PrescriptionQueryService(
                prescriptionRepository, prescriptionQueuePort, flowRecordRepository);
    }

    @Test
    void listReviewQueueDefaultsToPendingReview() {
        Prescription pending = pendingReviewPrescription();
        when(prescriptionQueuePort.listQueue(PrescriptionStatus.PENDING_REVIEW, 1, 20))
                .thenReturn(PageResponse.of(List.of(pending), 1, 20, 1));

        PageResponse<Prescription> result = queryService.listReviewQueue(pharmacist(), null, 1, 20);

        assertThat(result.total()).isEqualTo(1);
        assertThat(result.items()).containsExactly(pending);
        verify(prescriptionQueuePort).listQueue(PrescriptionStatus.PENDING_REVIEW, 1, 20);
    }

    @Test
    void listReviewQueueFiltersByStatus() {
        when(prescriptionQueuePort.listQueue(PrescriptionStatus.PENDING_DISPENSING, 2, 10))
                .thenReturn(PageResponse.of(List.of(), 2, 10, 0));

        PageResponse<Prescription> result = queryService.listReviewQueue(admin(), "PENDING_DISPENSING", 2, 10);

        assertThat(result.items()).isEmpty();
        verify(prescriptionQueuePort).listQueue(PrescriptionStatus.PENDING_DISPENSING, 2, 10);
    }

    @Test
    void listReviewQueueRejectsNonReviewer() {
        BizException exception = catchThrowableOfType(
                () -> queryService.listReviewQueue(patient(), "PENDING_REVIEW", 1, 20), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40301);
        verify(prescriptionQueuePort, never()).listQueue(any(), anyInt(), anyInt());
    }

    @Test
    void getTimelineReturnsRecordsInOrder() {
        when(prescriptionRepository.findAggregateById(1L)).thenReturn(Optional.of(pendingReviewPrescription()));
        PrescriptionFlowRecord submit = new PrescriptionFlowRecord(1L, 1L, PrescriptionAction.SUBMIT,
                PrescriptionStatus.DRAFT, PrescriptionStatus.PENDING_REVIEW, 2L, null, NOW);
        PrescriptionFlowRecord approve = new PrescriptionFlowRecord(2L, 1L, PrescriptionAction.APPROVE,
                PrescriptionStatus.PENDING_REVIEW, PrescriptionStatus.PENDING_DISPENSING, 5L, null,
                NOW.plusMinutes(1));
        when(flowRecordRepository.listByPrescriptionId(1L)).thenReturn(List.of(submit, approve));

        List<PrescriptionFlowRecord> result = queryService.getTimeline(pharmacist(), 1L);

        assertThat(result).containsExactly(submit, approve);
        verify(flowRecordRepository).listByPrescriptionId(1L);
    }

    @Test
    void getTimelineRejectsWhenNotVisible() {
        when(prescriptionRepository.findAggregateByIdAndPatientId(1L, 99L)).thenReturn(Optional.empty());

        BizException exception = catchThrowableOfType(
                () -> queryService.getTimeline(new CurrentUser(99L, Role.PATIENT, "他人"), 1L),
                BizException.class);

        assertThat(exception.getCode()).isEqualTo(40301);
        verify(flowRecordRepository, never()).listByPrescriptionId(anyLong());
    }

    @ParameterizedTest
    @CsvSource({
            "DRAFT,,false", "PENDING_REVIEW,,false", "REJECTED,,false",
            "CANCELLED,DRAFT_DISCARD,false", "CANCELLED,REJECTED_ABANDON,false",
            "PENDING_DISPENSING,,true", "DISPENSED,,true", "CANCELLED,EXPIRED,true"
    })
    void patientVisibilityIsConsistentAcrossLookups(PrescriptionStatus status, String reason, boolean visible) {
        Prescription rx = Prescription.reconstitute(1L, "RX001", 10L, 2L, 3L, "诊断", status,
                null, reason, NOW, null, null, 1, NOW, NOW, List.of(item()));
        when(prescriptionRepository.findAggregateByIdAndPatientId(1L, 3L)).thenReturn(Optional.of(rx));
        when(prescriptionRepository.findAggregateByOrderIdAndPatientId(10L, 3L)).thenReturn(Optional.of(rx));

        if (visible) {
            assertThat(queryService.getByOrderId(patient(), 10L)).isSameAs(rx);
            assertThat(queryService.getPrescription(patient(), 1L)).isSameAs(rx);
            queryService.getTimeline(patient(), 1L);
            verify(flowRecordRepository).listByPrescriptionId(1L);
        } else {
            assertThat(catchThrowableOfType(() -> queryService.getByOrderId(patient(), 10L),
                    BizException.class).getCode()).isEqualTo(40301);
            assertThat(catchThrowableOfType(() -> queryService.getPrescription(patient(), 1L),
                    BizException.class).getCode()).isEqualTo(40301);
            assertThat(catchThrowableOfType(() -> queryService.getTimeline(patient(), 1L),
                    BizException.class).getCode()).isEqualTo(40301);
            verify(flowRecordRepository, never()).listByPrescriptionId(anyLong());
        }
    }

    @Test
    void patientCannotReadDraftPrescriptionByOrder() {
        when(prescriptionRepository.findAggregateByOrderIdAndPatientId(10L, 3L))
                .thenReturn(Optional.of(prescriptionWithStatus(PrescriptionStatus.DRAFT)));

        BizException exception = catchThrowableOfType(
                () -> queryService.getByOrderId(patient(), 10L), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40301);
    }

    @Test
    void patientCanReadApprovedPrescriptionByOrder() {
        Prescription approved = prescriptionWithStatus(PrescriptionStatus.PENDING_DISPENSING);
        when(prescriptionRepository.findAggregateByOrderIdAndPatientId(10L, 3L))
                .thenReturn(Optional.of(approved));

        assertThat(queryService.getByOrderId(patient(), 10L)).isSameAs(approved);
    }

    @Test
    void adminCanQueryAnyStatusInRegulatorQueue() {
        when(prescriptionQueuePort.listQueue(PrescriptionStatus.DISPENSED, 1, 20))
                .thenReturn(PageResponse.of(List.of(), 1, 20, 0));

        PageResponse<Prescription> result = queryService.listReviewQueue(
                new CurrentUser(4L, Role.ADMIN, "管理员"), "DISPENSED", 1, 20);

        assertThat(result.items()).isEmpty();
        verify(prescriptionQueuePort).listQueue(PrescriptionStatus.DISPENSED, 1, 20);
    }

    @Test
    void pharmacistCannotQueryDispensedStatusInWorkQueue() {
        BizException exception = catchThrowableOfType(
                () -> queryService.listReviewQueue(
                        new CurrentUser(3L, Role.PHARMACIST, "药师"), "DISPENSED", 1, 20),
                BizException.class);

        assertThat(exception.getCode()).isEqualTo(40001);
        verify(prescriptionQueuePort, never()).listQueue(any(), anyInt(), anyInt());
    }

    @Test
    void listMineFiltersByPatientNameWithinCurrentDoctor() {
        Prescription rejected = prescriptionWithStatus(PrescriptionStatus.REJECTED);
        when(prescriptionRepository.countByDoctorId(2L, PrescriptionStatus.REJECTED, "张", null))
                .thenReturn(1L);
        when(prescriptionRepository.findByDoctorId(2L, PrescriptionStatus.REJECTED, "张", null,
                20, 0)).thenReturn(List.of(rejected));

        PageResponse<Prescription> result = queryService.listMine(doctor(), "rejected", " 张 ", null,
                1, 20);

        assertThat(result.items()).containsExactly(rejected);
        assertThat(result.total()).isEqualTo(1);
        verify(prescriptionRepository).findByDoctorId(2L, PrescriptionStatus.REJECTED, "张", null,
                20, 0);
    }

    @Test
    void listMineWithoutFiltersReturnsAllStatuses() {
        when(prescriptionRepository.countByDoctorId(2L, null, null, null)).thenReturn(0L);
        when(prescriptionRepository.findByDoctorId(2L, null, null, null, 20, 0))
                .thenReturn(List.of());

        PageResponse<Prescription> result = queryService.listMine(doctor(), null, null, null, 1, 20);

        assertThat(result.items()).isEmpty();
        verify(prescriptionRepository).countByDoctorId(2L, null, null, null);
    }

    @Test
    void listMineRejectsNonDoctor() {
        BizException exception = catchThrowableOfType(
                () -> queryService.listMine(patient(), null, null, null, 1, 20), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40301);
        verify(prescriptionRepository, never()).findByDoctorId(any(), any(), any(), any(),
                anyInt(), anyInt());
    }

    @Test
    void listMineRejectsUnknownStatus() {
        BizException exception = catchThrowableOfType(
                () -> queryService.listMine(doctor(), "NOT_A_STATUS", null, null, 1, 20),
                BizException.class);

        assertThat(exception.getCode()).isEqualTo(40001);
    }

    private CurrentUser doctor() {
        return new CurrentUser(2L, Role.DOCTOR, "张医生");
    }

    private CurrentUser pharmacist() {
        return new CurrentUser(5L, Role.PHARMACIST, "药师");
    }

    private CurrentUser admin() {
        return new CurrentUser(6L, Role.ADMIN, "管理员");
    }

    private CurrentUser patient() {
        return new CurrentUser(3L, Role.PATIENT, "患者");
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

    private Prescription prescriptionWithStatus(PrescriptionStatus status) {
        return Prescription.reconstitute(1L, "RX20261208100000", 10L, 2L, 3L, "上呼吸道感染",
                status, null, null, NOW, null, null, 1, NOW, NOW, List.of(item()));
    }
}
