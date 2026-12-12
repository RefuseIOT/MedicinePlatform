package com.medicine.platform.prescription.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.medicine.platform.catalog.domain.Drug;
import com.medicine.platform.catalog.domain.DrugRepository;
import com.medicine.platform.catalog.domain.DrugStatus;
import com.medicine.platform.common.audit.AuditPort;
import com.medicine.platform.common.exception.BizException;
import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.common.security.Role;
import com.medicine.platform.consultation.domain.ConsultationOrder;
import com.medicine.platform.consultation.domain.OrderRepository;
import com.medicine.platform.prescription.domain.DrugSafety;
import com.medicine.platform.prescription.domain.Prescription;
import com.medicine.platform.prescription.domain.PrescriptionFlowRecord;
import com.medicine.platform.prescription.domain.PrescriptionFlowRecordRepository;
import com.medicine.platform.prescription.domain.PrescriptionItem;
import com.medicine.platform.prescription.domain.PrescriptionRepository;
import com.medicine.platform.prescription.domain.PrescriptionStatus;

/**
 * 处方应用服务测试（Mockito，不起 Spring）。
 */
@ExtendWith(MockitoExtension.class)
class PrescriptionAppServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 8, 10, 0);
    private static final String DESCRIPTION = "咳嗽三天，晚上加重，想咨询是否需要拍片。";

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
    }

    @Test
    void createDraftAllowsEmptyItems() {
        when(orderRepository.findByIdAndDoctorIdForUpdate(10L, 2L)).thenReturn(Optional.of(inConsultationOrder()));

        Prescription result = appService.createDraft(doctor(), 10L, "", List.of());

        assertThat(result.getItems()).isEmpty();
        verify(prescriptionRepository).insert(result);
    }

    @Test
    void submitEmptyDraftDoesNotQueryDrugCatalog() {
        CurrentUser doctor = doctor();
        Prescription draft = Prescription.createDraft("RX-EMPTY", 10L, 2L, 1L,
                "联调用诊断", List.of(), LocalDateTime.now());
        when(prescriptionRepository.findAggregateByIdAndDoctorId(11L, 2L)).thenReturn(Optional.of(draft));

        BizException error = catchThrowableOfType(() -> appService.submit(doctor, 11L, 0), BizException.class);

        assertThat(error.getMessage()).contains("至少需要 1 条药品明细");
        verifyNoInteractions(drugRepository);
    }

    @Test
    void createDraftSucceedsWithItemSnapshots() {
        CurrentUser doctor = doctor();
        when(orderRepository.findByIdAndDoctorIdForUpdate(10L, 2L)).thenReturn(Optional.of(inConsultationOrder()));
        when(drugRepository.findById(100L)).thenReturn(Optional.of(drug()));

        Prescription result = appService.createDraft(doctor, 10L, "上呼吸道感染",
                List.of(command(100L)));

        assertThat(result.getStatus()).isEqualTo(PrescriptionStatus.DRAFT);
        assertThat(result.getDoctorId()).isEqualTo(2L);
        assertThat(result.getPatientId()).isEqualTo(3L);
        assertThat(result.getPrescriptionNo()).startsWith("RX");
        assertThat(result.getItems()).hasSize(1);
        PrescriptionItem item = result.getItems().get(0);
        assertThat(item.getDrugNameSnapshot()).isEqualTo("阿莫西林胶囊");
        assertThat(item.getSpecificationSnapshot()).isEqualTo("0.25g×24粒");
        assertThat(item.getUnitPriceSnapshot()).isEqualByComparingTo("18.50");
        verify(prescriptionRepository).insert(result);
    }

    @Test
    void createDraftConvertsGramDoseIntoMinimumUnits() {
        when(orderRepository.findByIdAndDoctorIdForUpdate(10L, 2L)).thenReturn(Optional.of(inConsultationOrder()));
        when(drugRepository.findById(100L)).thenReturn(Optional.of(drug()));
        when(drugSafetyPort.find(100L)).thenReturn(Optional.of(safety("0.25", "g")));

        Prescription result = appService.createDraft(doctor(), 10L, "上呼吸道感染",
                List.of(structuredCommand(100L, "0.5", "g", 3, 3)));

        // 0.25 g/粒，单次 0.5 g = 2 粒，每日 3 次、共 3 天 → 18 粒
        assertThat(result.getItems().get(0).getQuantity()).isEqualTo(18);
    }

    @Test
    void createDraftKeepsQuantityStableWhenDoseUnitChanges() {
        when(orderRepository.findByIdAndDoctorIdForUpdate(10L, 2L)).thenReturn(Optional.of(inConsultationOrder()));
        when(drugRepository.findById(100L)).thenReturn(Optional.of(drug()));
        when(drugSafetyPort.find(100L)).thenReturn(Optional.of(safety("0.25", "g")));

        // 500 mg 与 0.5 g 是同一剂量，单位切换后总量（最小单位数）和金额都不应变化
        Prescription result = appService.createDraft(doctor(), 10L, "上呼吸道感染",
                List.of(structuredCommand(100L, "500", "mg", 3, 3)));

        assertThat(result.getItems().get(0).getQuantity()).isEqualTo(18);
        assertThat(result.totalAmount()).isEqualByComparingTo("333.00");
    }

    @Test
    void createDraftRejectsWhenConvertedQuantityExceedsLimit() {
        when(orderRepository.findByIdAndDoctorIdForUpdate(10L, 2L)).thenReturn(Optional.of(inConsultationOrder()));
        when(drugRepository.findById(100L)).thenReturn(Optional.of(drug()));
        when(drugSafetyPort.find(100L)).thenReturn(Optional.of(safety("0.001", "g")));

        BizException exception = catchThrowableOfType(() -> appService.createDraft(doctor(), 10L,
                "上呼吸道感染", List.of(structuredCommand(100L, "10", "g", 3, 30))),
                BizException.class);

        assertThat(exception.getCode()).isEqualTo(40001);
        verify(prescriptionRepository, never()).insert(any());
    }

    @Test
    void createDraftRejectsWhenOrderNotOwnedByDoctor() {
        when(orderRepository.findByIdAndDoctorIdForUpdate(10L, 2L)).thenReturn(Optional.empty());

        BizException exception = catchThrowableOfType(() -> appService.createDraft(
                doctor(), 10L, "上呼吸道感染", List.of(command(100L))), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40301);
        verify(prescriptionRepository, never()).insert(any());
    }

    @Test
    void createDraftRejectsWhenOrderNotInConsultation() {
        when(orderRepository.findByIdAndDoctorIdForUpdate(10L, 2L)).thenReturn(Optional.of(paidOrder()));

        BizException exception = catchThrowableOfType(() -> appService.createDraft(
                doctor(), 10L, "上呼吸道感染", List.of(command(100L))), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40901);
        verify(prescriptionRepository, never()).insert(any());
    }

    @Test
    void createDraftRejectsWhenMoreThanFiveItems() {
        when(orderRepository.findByIdAndDoctorIdForUpdate(10L, 2L)).thenReturn(Optional.of(inConsultationOrder()));
        List<PrescriptionItemCommand> sixItems = IntStream.rangeClosed(1, 6)
                .mapToObj(i -> command(i))
                .toList();

        BizException exception = catchThrowableOfType(() -> appService.createDraft(
                doctor(), 10L, "上呼吸道感染", sixItems), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40001);
        verify(drugRepository, never()).findById(anyLong());
        verify(prescriptionRepository, never()).insert(any());
    }

    @Test
    void createDraftRejectsWhenDrugDisabled() {
        when(orderRepository.findByIdAndDoctorIdForUpdate(10L, 2L)).thenReturn(Optional.of(inConsultationOrder()));
        when(drugRepository.findById(100L)).thenReturn(Optional.of(disabledDrug()));

        BizException exception = catchThrowableOfType(() -> appService.createDraft(
                doctor(), 10L, "上呼吸道感染", List.of(command(100L))), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40001);
        verify(prescriptionRepository, never()).insert(any());
    }

    @Test
    void updateDraftSucceeds() {
        Prescription draft = draftPrescription();
        when(prescriptionRepository.findAggregateByIdAndDoctorId(1L, 2L)).thenReturn(Optional.of(draft));
        when(drugRepository.findById(200L)).thenReturn(Optional.of(drug2()));
        when(prescriptionRepository.updateWithVersion(draft, PrescriptionStatus.DRAFT, 0)).thenReturn(true);

        Prescription result = appService.updateDraft(doctor(), 1L, "新诊断",
                List.of(command(200L)), 0);

        assertThat(result.getDiagnosis()).isEqualTo("新诊断");
        assertThat(result.getVersion()).isEqualTo(1);
        assertThat(result.getItems()).hasSize(1);
        assertThat(result.getItems().get(0).getDrugId()).isEqualTo(200L);
        verify(prescriptionRepository).updateWithVersion(draft, PrescriptionStatus.DRAFT, 0);
    }

    @Test
    void updateDraftSucceedsWhenRejected() {
        Prescription rejected = rejectedPrescription();
        when(prescriptionRepository.findAggregateByIdAndDoctorId(1L, 2L)).thenReturn(Optional.of(rejected));
        when(drugRepository.findById(200L)).thenReturn(Optional.of(drug2()));
        when(prescriptionRepository.updateWithVersion(rejected, PrescriptionStatus.REJECTED, 1)).thenReturn(true);

        Prescription result = appService.updateDraft(doctor(), 1L, "新诊断",
                List.of(command(200L)), 1);

        assertThat(result.getDiagnosis()).isEqualTo("新诊断");
        assertThat(result.getVersion()).isEqualTo(2);
        verify(prescriptionRepository).updateWithVersion(rejected, PrescriptionStatus.REJECTED, 1);
    }

    @Test
    void updateDraftRejectsWhenPendingReview() {
        Prescription pending = pendingReviewPrescription();
        when(prescriptionRepository.findAggregateByIdAndDoctorId(1L, 2L)).thenReturn(Optional.of(pending));

        BizException exception = catchThrowableOfType(() -> appService.updateDraft(
                doctor(), 1L, "新诊断", List.of(command(200L)), 1), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40901);
        verify(drugRepository, never()).findById(anyLong());
        verify(prescriptionRepository, never()).updateWithVersion(any(), any(), anyInt());
    }

    @Test
    void submitSucceeds() {
        Prescription draft = draftPrescription();
        when(prescriptionRepository.findAggregateByIdAndDoctorId(1L, 2L)).thenReturn(Optional.of(draft));
        when(drugRepository.findEnabledByIds(any())).thenReturn(List.of(drug()));
        when(prescriptionRepository.updateWithVersion(draft, PrescriptionStatus.DRAFT, 0)).thenReturn(true);

        Prescription result = appService.submit(doctor(), 1L, 0);

        assertThat(result.getStatus()).isEqualTo(PrescriptionStatus.PENDING_REVIEW);
        assertThat(result.getVersion()).isEqualTo(1);
        assertThat(result.getSubmittedAt()).isNotNull();
        verify(flowRecordRepository).append(any(PrescriptionFlowRecord.class));
    }

    @Test
    void submitSucceedsWhenRejected() {
        Prescription rejected = rejectedPrescription();
        when(prescriptionRepository.findAggregateByIdAndDoctorId(1L, 2L)).thenReturn(Optional.of(rejected));
        when(drugRepository.findEnabledByIds(any())).thenReturn(List.of(drug()));
        when(prescriptionRepository.updateWithVersion(rejected, PrescriptionStatus.REJECTED, 1)).thenReturn(true);

        Prescription result = appService.submit(doctor(), 1L, 1);

        assertThat(result.getStatus()).isEqualTo(PrescriptionStatus.PENDING_REVIEW);
        assertThat(result.getVersion()).isEqualTo(2);
        assertThat(result.getRejectReason()).isNull();
        verify(prescriptionRepository).updateWithVersion(rejected, PrescriptionStatus.REJECTED, 1);
        verify(flowRecordRepository).append(any(PrescriptionFlowRecord.class));
    }

    @Test
    void submitRejectsWhenPendingReview() {
        Prescription pending = pendingReviewPrescription();
        when(prescriptionRepository.findAggregateByIdAndDoctorId(1L, 2L)).thenReturn(Optional.of(pending));

        BizException exception = catchThrowableOfType(
                () -> appService.submit(doctor(), 1L, 1), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40901);
        verify(drugRepository, never()).findEnabledByIds(any());
        verify(prescriptionRepository, never()).updateWithVersion(any(), any(), anyInt());
    }

    @Test
    void submitThrowsVersionConflictWhenUpdateAffectsZeroRows() {
        Prescription draft = draftPrescription();
        when(prescriptionRepository.findAggregateByIdAndDoctorId(1L, 2L)).thenReturn(Optional.of(draft));
        when(drugRepository.findEnabledByIds(any())).thenReturn(List.of(drug()));
        when(prescriptionRepository.updateWithVersion(draft, PrescriptionStatus.DRAFT, 0)).thenReturn(false);

        BizException exception = catchThrowableOfType(
                () -> appService.submit(doctor(), 1L, 0), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40902);
        verify(flowRecordRepository, never()).append(any());
    }

    @Test
    void withdrawSucceedsFromPendingReview() {
        Prescription pending = pendingReviewPrescription();
        when(prescriptionRepository.findAggregateByIdAndDoctorId(1L, 2L)).thenReturn(Optional.of(pending));
        when(prescriptionRepository.updateWithVersion(pending, PrescriptionStatus.PENDING_REVIEW, 1))
                .thenReturn(true);

        Prescription result = appService.withdraw(doctor(), 1L, 1);

        assertThat(result.getStatus()).isEqualTo(PrescriptionStatus.DRAFT);
        verify(flowRecordRepository).append(any());
    }

    @Test
    void cancelDiscardsDraftPrescription() {
        Prescription draft = draftPrescription();
        when(prescriptionRepository.findAggregateByIdAndDoctorId(1L, 2L)).thenReturn(Optional.of(draft));
        when(prescriptionRepository.updateWithVersion(draft, PrescriptionStatus.DRAFT, 0)).thenReturn(true);

        Prescription result = appService.cancel(doctor(), 1L, 0, "患者改为线下就诊");

        assertThat(result.getStatus()).isEqualTo(PrescriptionStatus.CANCELLED);
        verify(flowRecordRepository).append(any());
    }

    @Test
    void cancelAbandonsRejectedPrescription() {
        Prescription rejected = rejectedPrescription();
        when(prescriptionRepository.findAggregateByIdAndDoctorId(1L, 2L)).thenReturn(Optional.of(rejected));
        when(prescriptionRepository.updateWithVersion(rejected, PrescriptionStatus.REJECTED, 1))
                .thenReturn(true);

        Prescription result = appService.cancel(doctor(), 1L, 1, "改用其他治疗方案");

        assertThat(result.getStatus()).isEqualTo(PrescriptionStatus.CANCELLED);
    }

    @Test
    void cancelRejectsPendingReviewPrescription() {
        Prescription pending = pendingReviewPrescription();
        when(prescriptionRepository.findAggregateByIdAndDoctorId(1L, 2L)).thenReturn(Optional.of(pending));

        BizException exception = catchThrowableOfType(
                () -> appService.cancel(doctor(), 1L, 1, "不想要了"), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40901);
        verify(flowRecordRepository, never()).append(any());
    }

    @Test
    void dispenseReturnsFirstResultWhenAlreadyDispensed() {
        Prescription dispensed = Prescription.reconstitute(1L, "RX20261208100000", 10L, 2L, 3L,
                "上呼吸道感染", PrescriptionStatus.DISPENSED, null, null, NOW, NOW.plusDays(3), NOW,
                4, NOW, NOW, List.of(item()));
        when(prescriptionRepository.findAggregateById(1L)).thenReturn(Optional.of(dispensed));

        Prescription result = appService.dispense(
                new CurrentUser(5L, Role.PHARMACIST, "药师"), 1L, 4, "PH-2026-0001");

        assertThat(result.getStatus()).isEqualTo(PrescriptionStatus.DISPENSED);
        verify(prescriptionRepository, never()).updateWithVersion(any(), any(), anyInt());
        verify(flowRecordRepository, never()).append(any());
    }

    private CurrentUser doctor() {
        return new CurrentUser(2L, Role.DOCTOR, "医生");
    }

    private ConsultationOrder inConsultationOrder() {
        ConsultationOrder order = ConsultationOrder.create("ORD20261208000001", 3L, 2L,
                DESCRIPTION, new BigDecimal("49.00"), NOW);
        order.pay(3L, 0, NOW.plusMinutes(1));
        order.accept(2L, 1, NOW.plusMinutes(2));
        return order;
    }

    private ConsultationOrder paidOrder() {
        ConsultationOrder order = ConsultationOrder.create("ORD20261208000001", 3L, 2L,
                DESCRIPTION, new BigDecimal("49.00"), NOW);
        order.pay(3L, 0, NOW.plusMinutes(1));
        return order;
    }

    private Drug drug() {
        return Drug.reconstitute(100L, "DRUG001", "阿莫西林胶囊", "0.25g×24粒",
                new BigDecimal("18.50"), true, DrugStatus.ENABLED, 0, NOW, NOW);
    }

    private Drug drug2() {
        return Drug.reconstitute(200L, "DRUG002", "布洛芬缓释胶囊", "0.3g×20粒",
                new BigDecimal("22.80"), false, DrugStatus.ENABLED, 0, NOW, NOW);
    }

    private Drug disabledDrug() {
        return Drug.reconstitute(100L, "DRUG001", "阿莫西林胶囊", "0.25g×24粒",
                new BigDecimal("18.50"), true, DrugStatus.DISABLED, 0, NOW, NOW);
    }

    private PrescriptionItemCommand command(long drugId) {
        return new PrescriptionItemCommand(drugId, 2, "每日 3 次，每次 1 片", 3);
    }

    private PrescriptionItemCommand structuredCommand(long drugId, String dose, String unit,
                                                      int frequency, int days) {
        String dosage = "每次 " + dose + unit + "，每日 " + frequency + " 次，共 " + days + " 天";
        return new PrescriptionItemCommand(drugId, 1, dosage, days, new BigDecimal(dose), unit,
                frequency);
    }

    private DrugSafety safety(String strength, String unit) {
        return new DrugSafety(100L, "阿莫西林胶囊", new BigDecimal(strength), unit,
                new BigDecimal("1.500"), 7, "PENICILLIN", "RESTRICTED");
    }

    private PrescriptionItem item() {
        return PrescriptionItem.reconstitute(null, 100L, "阿莫西林胶囊", "0.25g×24粒",
                new BigDecimal("18.50"), 2, "每日 3 次，每次 1 片", 3, 1);
    }

    private Prescription draftPrescription() {
        return Prescription.reconstitute(1L, "RX20261208100000", 10L, 2L, 3L, "上呼吸道感染",
                PrescriptionStatus.DRAFT, null, null, null, null, null, 0, NOW, NOW, List.of(item()));
    }

    private Prescription pendingReviewPrescription() {
        return Prescription.reconstitute(1L, "RX20261208100000", 10L, 2L, 3L, "上呼吸道感染",
                PrescriptionStatus.PENDING_REVIEW, null, null, NOW, null, null, 1, NOW, NOW,
                List.of(item()));
    }

    private Prescription rejectedPrescription() {
        return Prescription.reconstitute(1L, "RX20261208100000", 10L, 2L, 3L, "上呼吸道感染",
                PrescriptionStatus.REJECTED, "用药剂量与诊断不符，请重新评估后开具。", null, null, null, null,
                1, NOW, NOW, List.of(item()));
    }
}
