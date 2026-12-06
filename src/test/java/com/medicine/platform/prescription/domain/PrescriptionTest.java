package com.medicine.platform.prescription.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.medicine.platform.common.exception.BizException;

/**
 * 处方聚合的业务规则测试：创建、编辑、T1～T9、归属、版本与金额。
 */
class PrescriptionTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 2, 10, 0);
    private static final Long DOCTOR = 2L;
    private static final Long PATIENT = 3L;

    @Test
    void createDraftAllowsEmptyItemsAndBlankDiagnosis() {
        Prescription prescription = Prescription.createDraft("RX202612020001", 1L, DOCTOR, PATIENT,
                null, List.of(), NOW);

        assertThat(prescription.getStatus()).isEqualTo(PrescriptionStatus.DRAFT);
        assertThat(prescription.getVersion()).isZero();
        assertThat(prescription.getDiagnosis()).isEmpty();
        assertThat(prescription.getItems()).isEmpty();
        assertThat(prescription.isEditable()).isTrue();
    }

    @Test
    void createDraftRejectsMoreThanFiveItems() {
        BizException exception = catchThrowableOfType(() -> draft(6), BizException.class);
        assertCode(exception, 40002);
    }

    @Test
    void createDraftRejectsDuplicateDrug() {
        BizException exception = catchThrowableOfType(() -> Prescription.createDraft(
                "RX202612020001", 1L, DOCTOR, PATIENT, "诊断",
                List.of(item(1, 1), item(1, 2)), NOW), BizException.class);
        assertCode(exception, 40002);
    }

    @Test
    void submitDraftMovesToPendingReviewAndReturnsT1Record() {
        Prescription prescription = draft(2);

        PrescriptionFlowRecord record = prescription.submit(DOCTOR, enabled(1, 2), 0, NOW.plusMinutes(5));

        assertThat(prescription.getStatus()).isEqualTo(PrescriptionStatus.PENDING_REVIEW);
        assertThat(prescription.getVersion()).isEqualTo(1);
        assertThat(prescription.getSubmittedAt()).isEqualTo(NOW.plusMinutes(5));
        assertThat(prescription.isEditable()).isFalse();
        assertThat(record.action()).isEqualTo(PrescriptionAction.SUBMIT);
        assertThat(record.fromStatus()).isEqualTo(PrescriptionStatus.DRAFT);
        assertThat(record.toStatus()).isEqualTo(PrescriptionStatus.PENDING_REVIEW);
        assertThat(record.operatorId()).isEqualTo(DOCTOR);
        assertThat(record.createdAt()).isEqualTo(NOW.plusMinutes(5));
    }

    @Test
    void submitWithoutDiagnosisIsRejected() {
        Prescription prescription = Prescription.createDraft("RX202612020001", 1L, DOCTOR, PATIENT,
                "", List.of(item(1, 1)), NOW);

        BizException exception = catchThrowableOfType(
                () -> prescription.submit(DOCTOR, enabled(1), 0, NOW), BizException.class);
        assertCode(exception, 40002);
        assertThat(prescription.getStatus()).isEqualTo(PrescriptionStatus.DRAFT);
    }

    @Test
    void submitWithoutItemsIsRejected() {
        Prescription prescription = draft(0);
        BizException exception = catchThrowableOfType(
                () -> prescription.submit(DOCTOR, enabled(1), 0, NOW), BizException.class);
        assertCode(exception, 40002);
    }

    @Test
    void submitWithDisabledDrugIsRejected() {
        Prescription prescription = draft(1);
        BizException exception = catchThrowableOfType(
                () -> prescription.submit(DOCTOR, enabled(), 0, NOW), BizException.class);
        assertCode(exception, 40002);
        assertThat(prescription.getStatus()).isEqualTo(PrescriptionStatus.DRAFT);
    }

    @Test
    void submitRejectsWhenAnyItemDrugIsNotEnabled() {
        Prescription prescription = draft(2);
        BizException exception = catchThrowableOfType(
                () -> prescription.submit(DOCTOR, enabled(1), 0, NOW), BizException.class);
        assertCode(exception, 40002);
        assertThat(prescription.getStatus()).isEqualTo(PrescriptionStatus.DRAFT);
        assertThat(prescription.getVersion()).isZero();
    }

    @Test
    void submitByAnotherDoctorIsForbidden() {
        Prescription prescription = draft(1);
        BizException exception = catchThrowableOfType(
                () -> prescription.submit(99L, enabled(1), 0, NOW), BizException.class);
        assertCode(exception, 40301);
    }

    @Test
    void submitWithStaleVersionIsRejected() {
        Prescription prescription = draft(1);
        BizException exception = catchThrowableOfType(
                () -> prescription.submit(DOCTOR, enabled(1), 1, NOW), BizException.class);
        assertCode(exception, 40902);
        assertThat(exception.getData()).isNotNull();
    }

    @Test
    void withdrawReturnsToDraftAndReturnsT2Record() {
        Prescription prescription = pendingReview();

        PrescriptionFlowRecord record = prescription.withdraw(DOCTOR, 1, NOW.plusHours(1));

        assertThat(prescription.getStatus()).isEqualTo(PrescriptionStatus.DRAFT);
        assertThat(prescription.getVersion()).isEqualTo(2);
        assertThat(prescription.getSubmittedAt()).isNull();
        assertThat(record.action()).isEqualTo(PrescriptionAction.WITHDRAW);
        assertThat(record.toStatus()).isEqualTo(PrescriptionStatus.DRAFT);
    }

    @Test
    void withdrawByAnotherDoctorIsForbidden() {
        Prescription prescription = pendingReview();
        BizException exception = catchThrowableOfType(
                () -> prescription.withdraw(99L, 1, NOW), BizException.class);
        assertCode(exception, 40301);
    }

    @Test
    void approveSetsThreeDayValidityAndReturnsT3Record() {
        Prescription prescription = pendingReview();
        LocalDateTime reviewedAt = NOW.plusHours(1);

        PrescriptionFlowRecord record = prescription.approve(9L, 1, reviewedAt);

        assertThat(prescription.getStatus()).isEqualTo(PrescriptionStatus.PENDING_DISPENSING);
        assertThat(prescription.getVersion()).isEqualTo(2);
        assertThat(prescription.getValidUntil()).isEqualTo(reviewedAt.plusDays(3));
        assertThat(record.action()).isEqualTo(PrescriptionAction.APPROVE);
        assertThat(record.operatorId()).isEqualTo(9L);
        assertThat(record.reason()).isNull();
    }

    @Test
    void approveWithNullNowDoesNotMutateAggregate() {
        Prescription prescription = pendingReview();

        assertThatThrownBy(() -> prescription.approve(9L, 1, null))
                .isInstanceOf(NullPointerException.class);

        assertThat(prescription.getStatus()).isEqualTo(PrescriptionStatus.PENDING_REVIEW);
        assertThat(prescription.getVersion()).isEqualTo(1);
        assertThat(prescription.getValidUntil()).isNull();
    }

    @Test
    void rejectRequiresAtLeastTenCharacters() {
        Prescription prescription = pendingReview();

        BizException exception = catchThrowableOfType(
                () -> prescription.reject(9L, "太短了", 1, NOW), BizException.class);
        assertCode(exception, 40002);
        assertThat(prescription.getStatus()).isEqualTo(PrescriptionStatus.PENDING_REVIEW);
    }

    @Test
    void rejectStoresReasonAndReturnsT4Record() {
        Prescription prescription = pendingReview();
        String reason = "阿莫西林与患者过敏史冲突，请更换药品。";

        PrescriptionFlowRecord record = prescription.reject(9L, reason, 1, NOW.plusHours(2));

        assertThat(prescription.getStatus()).isEqualTo(PrescriptionStatus.REJECTED);
        assertThat(prescription.getRejectReason()).isEqualTo(reason);
        assertThat(record.action()).isEqualTo(PrescriptionAction.REJECT);
        assertThat(record.reason()).isEqualTo(reason);
    }

    @Test
    void resubmitFromRejectedReturnsToPendingReviewAndReturnsT5Record() {
        Prescription prescription = pendingReview();
        prescription.reject(9L, "阿莫西林与患者过敏史冲突，请更换药品。", 1, NOW.plusHours(2));
        prescription.updateDraft(DOCTOR, " adjusted diagnosis ", List.of(item(2, 1)), 2, NOW.plusHours(3));

        PrescriptionFlowRecord record = prescription.submit(DOCTOR, enabled(2), 3, NOW.plusHours(4));

        assertThat(prescription.getStatus()).isEqualTo(PrescriptionStatus.PENDING_REVIEW);
        assertThat(prescription.getVersion()).isEqualTo(4);
        assertThat(prescription.getRejectReason()).isNull();
        assertThat(record.action()).isEqualTo(PrescriptionAction.RESUBMIT);
        assertThat(record.fromStatus()).isEqualTo(PrescriptionStatus.REJECTED);
    }

    @Test
    void updateDraftIsRejectedAfterSubmit() {
        Prescription prescription = pendingReview();
        BizException exception = catchThrowableOfType(
                () -> prescription.updateDraft(DOCTOR, "新诊断", List.of(item(3, 1)), 1, NOW),
                BizException.class);
        assertCode(exception, 40901);
    }

    @Test
    void updateDraftFromRejectedIsAllowed() {
        Prescription prescription = pendingReview();
        prescription.reject(9L, "阿莫西林与患者过敏史冲突，请更换药品。", 1, NOW.plusHours(2));

        prescription.updateDraft(DOCTOR, "新诊断", List.of(item(2, 1)), 2, NOW.plusHours(3));

        assertThat(prescription.getStatus()).isEqualTo(PrescriptionStatus.REJECTED);
        assertThat(prescription.getVersion()).isEqualTo(3);
        assertThat(prescription.getDiagnosis()).isEqualTo("新诊断");
        assertThat(prescription.getItems()).hasSize(1);
    }

    @Test
    void updateDraftInvalidItemsDoNotMutateAggregate() {
        Prescription prescription = draft(1);
        String originalDiagnosis = prescription.getDiagnosis();

        BizException exception = catchThrowableOfType(
                () -> prescription.updateDraft(DOCTOR, "新诊断",
                        List.of(item(2, 1), item(2, 2)), 0, NOW.plusMinutes(1)),
                BizException.class);

        assertCode(exception, 40002);
        assertThat(prescription.getDiagnosis()).isEqualTo(originalDiagnosis);
        assertThat(prescription.getItems()).hasSize(1);
        assertThat(prescription.getVersion()).isZero();
        assertThat(prescription.getUpdatedAt()).isEqualTo(NOW);
    }

    @Test
    void updateDraftTooLongDiagnosisDoesNotMutateAggregate() {
        Prescription prescription = draft(1);
        List<PrescriptionItem> originalItems = prescription.getItems();

        BizException exception = catchThrowableOfType(
                () -> prescription.updateDraft(DOCTOR, "诊".repeat(501), List.of(item(2, 1)), 0,
                        NOW.plusMinutes(1)),
                BizException.class);

        assertCode(exception, 40002);
        assertThat(prescription.getDiagnosis()).isEqualTo("上呼吸道感染");
        assertThat(prescription.getItems()).isEqualTo(originalItems);
        assertThat(prescription.getVersion()).isZero();
    }

    @Test
    void discardDraftReturnsT7Record() {
        Prescription prescription = draft(1);

        PrescriptionFlowRecord record = prescription.discard(DOCTOR, "患者取消问诊", 0, NOW.plusMinutes(1));

        assertThat(prescription.getStatus()).isEqualTo(PrescriptionStatus.CANCELLED);
        assertThat(prescription.getCancelReason()).isEqualTo("DRAFT_DISCARD");
        assertThat(record.action()).isEqualTo(PrescriptionAction.DISCARD);
        assertThat(record.toStatus()).isEqualTo(PrescriptionStatus.CANCELLED);
        assertThat(record.reason()).isEqualTo("患者取消问诊");
    }

    @Test
    void abandonRejectedReturnsT6Record() {
        Prescription prescription = pendingReview();
        prescription.reject(9L, "阿莫西林与患者过敏史冲突，请更换药品。", 1, NOW.plusHours(2));

        PrescriptionFlowRecord record = prescription.abandon(DOCTOR, "改为线下就诊", 2, NOW.plusHours(3));

        assertThat(prescription.getStatus()).isEqualTo(PrescriptionStatus.CANCELLED);
        assertThat(prescription.getCancelReason()).isEqualTo("REJECTED_ABANDON");
        assertThat(record.action()).isEqualTo(PrescriptionAction.ABANDON);
        assertThat(record.reason()).isEqualTo("改为线下就诊");
    }

    @Test
    void dispenseWithinValidityReturnsT8Record() {
        Prescription prescription = pendingReview();
        prescription.approve(9L, 1, NOW.plusHours(1));
        LocalDateTime dispensedAt = prescription.getValidUntil().minusHours(1);

        PrescriptionFlowRecord record = prescription.dispense(9L, 2, dispensedAt);

        assertThat(prescription.getStatus()).isEqualTo(PrescriptionStatus.DISPENSED);
        assertThat(prescription.getDispensedAt()).isEqualTo(dispensedAt);
        assertThat(prescription.getVersion()).isEqualTo(3);
        assertThat(record.action()).isEqualTo(PrescriptionAction.DISPENSE);
    }

    @Test
    void dispenseAfterValidityIsRejected() {
        Prescription prescription = pendingReview();
        prescription.approve(9L, 1, NOW.plusHours(1));

        BizException exception = catchThrowableOfType(
                () -> prescription.dispense(9L, 2, prescription.getValidUntil().plusSeconds(1)),
                BizException.class);
        assertCode(exception, 40901);
        assertThat(prescription.getStatus()).isEqualTo(PrescriptionStatus.PENDING_DISPENSING);
    }

    @Test
    void dispenseAtExactlyValidUntilIsAllowed() {
        Prescription prescription = pendingReview();
        prescription.approve(9L, 1, NOW.plusHours(1));

        prescription.dispense(9L, 2, prescription.getValidUntil());

        assertThat(prescription.getStatus()).isEqualTo(PrescriptionStatus.DISPENSED);
    }

    @Test
    void expireAtExactlyValidUntilIsRejected() {
        Prescription prescription = pendingReview();
        prescription.approve(9L, 1, NOW.plusHours(1));

        BizException exception = catchThrowableOfType(
                () -> prescription.expire(2, prescription.getValidUntil()), BizException.class);
        assertCode(exception, 40901);
    }

    @Test
    void expireAfterValidityReturnsT9RecordWithSystemOperator() {
        Prescription prescription = pendingReview();
        prescription.approve(9L, 1, NOW.plusHours(1));

        PrescriptionFlowRecord record = prescription.expire(2, prescription.getValidUntil().plusSeconds(1));

        assertThat(prescription.getStatus()).isEqualTo(PrescriptionStatus.CANCELLED);
        assertThat(prescription.getCancelReason()).isEqualTo("EXPIRED");
        assertThat(record.action()).isEqualTo(PrescriptionAction.EXPIRE);
        assertThat(record.operatorId()).isNull();
    }

    @Test
    void expireBeforeValidityIsRejected() {
        Prescription prescription = pendingReview();
        prescription.approve(9L, 1, NOW.plusHours(1));

        BizException exception = catchThrowableOfType(
                () -> prescription.expire(2, prescription.getValidUntil().minusSeconds(1)),
                BizException.class);
        assertCode(exception, 40901);
    }

    @Test
    void approveDraftIsRejectedByStateMachine() {
        Prescription prescription = draft(1);
        BizException exception = catchThrowableOfType(
                () -> prescription.approve(9L, 0, NOW), BizException.class);
        assertCode(exception, 40901);
    }

    @Test
    void totalAmountSumsItemSubtotals() {
        Prescription prescription = draft(2);
        assertThat(prescription.totalAmount()).isEqualByComparingTo("40.00");
    }

    @Test
    void itemsAreExposedAsImmutableCopy() {
        Prescription prescription = draft(1);
        assertThatThrownBy(() -> prescription.getItems().clear())
                .isInstanceOf(UnsupportedOperationException.class);
    }

    private PrescriptionItem item(long drugId, int sortNo) {
        return PrescriptionItem.create(drugId, "药品" + drugId, "规格" + drugId,
                new BigDecimal("10.00"), 2, "每日 3 次，每次 1 片", 3, sortNo);
    }

    private Prescription draft(int itemCount) {
        List<PrescriptionItem> items = new ArrayList<>();
        for (int i = 1; i <= itemCount; i++) {
            items.add(item(i, i));
        }
        return Prescription.createDraft("RX202612020001", 1L, DOCTOR, PATIENT,
                "上呼吸道感染", items, NOW);
    }

    private Prescription pendingReview() {
        Prescription prescription = draft(2);
        prescription.submit(DOCTOR, enabled(1, 2), 0, NOW.plusMinutes(5));
        return prescription;
    }

    private Set<Long> enabled(long... drugIds) {
        Set<Long> ids = new HashSet<>();
        for (long drugId : drugIds) {
            ids.add(drugId);
        }
        return ids;
    }

    private void assertCode(Throwable throwable, int code) {
        assertThat(throwable).isInstanceOf(BizException.class);
        assertThat(((BizException) throwable).getCode()).isEqualTo(code);
    }
}
