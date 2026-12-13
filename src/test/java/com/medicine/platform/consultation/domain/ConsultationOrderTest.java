package com.medicine.platform.consultation.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.medicine.platform.common.exception.BizException;

/**
 * 问诊订单聚合测试：支付/接诊/拒诊/取消/结束与版本协议。
 */
class ConsultationOrderTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 2, 10, 0);
    private static final String DESCRIPTION = "反复咳嗽三天，无发热，想咨询是否需要拍片。";

    @Test
    void createRejectsTooShortDescription() {
        BizException exception = catchThrowableOfType(() -> ConsultationOrder.create(
                "CO202612020001", 1L, 2L, "太短了", new BigDecimal("49.00"), NOW), BizException.class);
        assertCode(exception, 40002);
    }

    @Test
    void createRejectsSamePatientAndDoctor() {
        BizException exception = catchThrowableOfType(() -> ConsultationOrder.create(
                "CO202612020001", 1L, 1L, DESCRIPTION, new BigDecimal("49.00"), NOW), BizException.class);
        assertCode(exception, 40002);
    }

    @Test
    void payMovesToPendingAccept() {
        ConsultationOrder order = order();

        order.pay(1L, 0, NOW.plusMinutes(5));

        assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING_ACCEPT);
        assertThat(order.getPaidAt()).isEqualTo(NOW.plusMinutes(5));
        assertThat(order.getVersion()).isEqualTo(1);
    }

    @Test
    void payAfterThirtyMinutesIsRejected() {
        ConsultationOrder order = order();
        BizException exception = catchThrowableOfType(
                () -> order.pay(1L, 0, NOW.plusMinutes(31)), BizException.class);
        assertCode(exception, 40901);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);
    }

    @Test
    void payAtExactlyThirtyMinutesIsAllowed() {
        ConsultationOrder order = order();
        order.pay(1L, 0, NOW.plusMinutes(30));
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING_ACCEPT);
    }

    @Test
    void payByAnotherPatientIsForbidden() {
        ConsultationOrder order = order();
        BizException exception = catchThrowableOfType(
                () -> order.pay(99L, 0, NOW), BizException.class);
        assertCode(exception, 40301);
    }

    @Test
    void payTwiceIsRejected() {
        ConsultationOrder order = paid();
        BizException exception = catchThrowableOfType(
                () -> order.pay(1L, 1, NOW.plusMinutes(10)), BizException.class);
        assertCode(exception, 40901);
    }

    @Test
    void acceptMovesToInConsultation() {
        ConsultationOrder order = paid();

        order.accept(2L, 1, NOW.plusHours(1));

        assertThat(order.getStatus()).isEqualTo(OrderStatus.IN_CONSULTATION);
        assertThat(order.getAcceptedAt()).isEqualTo(NOW.plusHours(1));
        assertThat(order.getVersion()).isEqualTo(2);
    }

    @Test
    void acceptAfterTwentyFourHoursIsRejected() {
        ConsultationOrder order = paid();
        BizException exception = catchThrowableOfType(
                () -> order.accept(2L, 1, NOW.plusMinutes(5).plusHours(25)), BizException.class);
        assertCode(exception, 40901);
    }

    @Test
    void acceptAtExactlyTwentyFourHoursIsAllowed() {
        ConsultationOrder order = paid();
        order.accept(2L, 1, NOW.plusMinutes(5).plusHours(24));
        assertThat(order.getStatus()).isEqualTo(OrderStatus.IN_CONSULTATION);
    }

    @Test
    void acceptByAnotherDoctorIsForbidden() {
        ConsultationOrder order = paid();
        BizException exception = catchThrowableOfType(
                () -> order.accept(99L, 1, NOW.plusHours(1)), BizException.class);
        assertCode(exception, 40301);
    }

    @Test
    void acceptWithoutPaidAtIsRejected() {
        ConsultationOrder order = ConsultationOrder.reconstitute(100L, "CO202612020001", 1L, 2L,
                DESCRIPTION, new BigDecimal("49.00"), OrderStatus.PENDING_ACCEPT, null,
                null, null, null, RefundStatus.NONE, false, 0, NOW, NOW);

        BizException exception = catchThrowableOfType(
                () -> order.accept(2L, 0, NOW.plusHours(1)), BizException.class);
        assertCode(exception, 40901);
    }

    @Test
    void rejectRequiresReasonAndMarksRefundPending() {
        ConsultationOrder order = paid();

        order.reject(2L, "病情需要线下检查，不适合线上问诊", 1, NOW.plusHours(1));

        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(order.getCancelReason()).isEqualTo("病情需要线下检查，不适合线上问诊");
        assertThat(order.getRefundStatus()).isEqualTo(RefundStatus.PENDING);
        assertThat(order.getVersion()).isEqualTo(2);
    }

    @Test
    void rejectWithOneCharacterReasonIsRejected() {
        ConsultationOrder order = paid();
        BizException exception = catchThrowableOfType(
                () -> order.reject(2L, "不", 1, NOW.plusHours(1)), BizException.class);
        assertCode(exception, 40002);
    }

    @ParameterizedTest
    @ValueSource(ints = {2, 4, 256})
    void rejectRejectsOutOfRangeAfterTrimming(int length) {
        ConsultationOrder order = paid();
        BizException ex = catchThrowableOfType(
                () -> order.reject(2L, "  " + "字".repeat(length) + "  ", 1, NOW.plusHours(1)), BizException.class);
        assertCode(ex, 40002);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING_ACCEPT);
        assertThat(order.getVersion()).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(ints = {5, 255})
    void rejectAcceptsTrimmedBoundaryLengths(int length) {
        ConsultationOrder order = paid();
        String reason = "字".repeat(length);
        order.reject(2L, "  " + reason + "  ", 1, NOW.plusHours(1));
        assertThat(order.getCancelReason()).isEqualTo(reason);
        assertThat(order.getRefundStatus()).isEqualTo(RefundStatus.PENDING);
    }

    @Test
    void markRefundedCompletesPendingRefund() {
        ConsultationOrder order = paid();
        order.reject(2L, "病情需要线下检查，不适合线上问诊", 1, NOW.plusHours(1));

        order.markRefunded(2, NOW.plusHours(2));

        assertThat(order.getRefundStatus()).isEqualTo(RefundStatus.REFUNDED);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(order.getVersion()).isEqualTo(3);
    }

    @Test
    void markRefundedWithoutPendingRefundIsRejected() {
        ConsultationOrder order = order();
        order.cancelByPatient(1L, null, 0, NOW.plusMinutes(3));

        BizException exception = catchThrowableOfType(
                () -> order.markRefunded(1, NOW.plusMinutes(4)), BizException.class);
        assertCode(exception, 40901);
    }

    @Test
    void cancelUnpaidOrderByPatient() {
        ConsultationOrder order = order();

        order.cancelByPatient(1L, null, 0, NOW.plusMinutes(3));

        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(order.getCancelReason()).isEqualTo("患者取消");
        assertThat(order.getRefundStatus()).isEqualTo(RefundStatus.NONE);
    }

    @Test
    void cancelPaidOrderByPatientMarksRefundPending() {
        ConsultationOrder order = paid();

        order.cancelByPatient(1L, "不想看了", 1, NOW.plusMinutes(5).plusHours(1));

        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(order.getCancelReason()).isEqualTo("不想看了");
        assertThat(order.getRefundStatus()).isEqualTo(RefundStatus.PENDING);
    }

    @Test
    void systemCancelBeforeTimeoutIsRejected() {
        ConsultationOrder order = order();
        BizException exception = catchThrowableOfType(
                () -> order.cancelBySystem("超时未支付", 0, NOW.plusMinutes(10)), BizException.class);
        assertCode(exception, 40901);
    }

    @Test
    void systemCancelAfterPaymentTimeout() {
        ConsultationOrder order = order();

        order.cancelBySystem("超时未支付", 0, NOW.plusMinutes(31));

        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(order.getCancelReason()).isEqualTo("超时未支付");
        assertThat(order.getRefundStatus()).isEqualTo(RefundStatus.NONE);
    }

    @Test
    void systemCancelAfterAcceptTimeoutMarksRefundPending() {
        ConsultationOrder order = paid();

        order.cancelBySystem("医生超时未接诊", 1, NOW.plusMinutes(5).plusHours(25));

        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(order.getRefundStatus()).isEqualTo(RefundStatus.PENDING);
    }

    @Test
    void systemCancelOnInConsultationIsRejected() {
        ConsultationOrder order = inConsultation();
        BizException exception = catchThrowableOfType(
                () -> order.cancelBySystem("不应取消", 2, NOW.plusHours(30)), BizException.class);
        assertCode(exception, 40901);
    }

    @Test
    void systemCancelOnCompletedIsRejected() {
        ConsultationOrder order = inConsultation();
        order.finish(2L, true, false, 2, NOW.plusHours(2));
        BizException exception = catchThrowableOfType(
                () -> order.cancelBySystem("不应取消", 3, NOW.plusHours(30)), BizException.class);
        assertCode(exception, 40901);
    }

    @Test
    void finishWithoutPrescriptionAndWithoutFlagIsRejected() {
        ConsultationOrder order = inConsultation();
        BizException exception = catchThrowableOfType(
                () -> order.finish(2L, false, false, 2, NOW.plusHours(2)), BizException.class);
        assertCode(exception, 40901);
    }

    @Test
    void finishWithPrescriptionAllowed() {
        ConsultationOrder order = inConsultation();

        order.finish(2L, false, true, 2, NOW.plusHours(2));

        assertThat(order.getStatus()).isEqualTo(OrderStatus.COMPLETED);
        assertThat(order.getCompletedAt()).isEqualTo(NOW.plusHours(2));
        assertThat(order.isNoPrescription()).isFalse();
        assertThat(order.getVersion()).isEqualTo(3);
    }

    @Test
    void finishWithNoPrescriptionFlagAllowed() {
        ConsultationOrder order = inConsultation();

        order.finish(2L, true, false, 2, NOW.plusHours(2));

        assertThat(order.getStatus()).isEqualTo(OrderStatus.COMPLETED);
        assertThat(order.isNoPrescription()).isTrue();
    }

    @Test
    void finishWithBothPrescriptionAndNoPrescriptionFlagIsRejected() {
        ConsultationOrder order = inConsultation();

        BizException exception = catchThrowableOfType(
                () -> order.finish(2L, true, true, 2, NOW.plusHours(2)), BizException.class);

        assertCode(exception, 40901);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.IN_CONSULTATION);
        assertThat(order.isNoPrescription()).isFalse();
    }

    @Test
    void finishByAnotherDoctorIsForbidden() {
        ConsultationOrder order = inConsultation();
        BizException exception = catchThrowableOfType(
                () -> order.finish(99L, true, false, 2, NOW.plusHours(2)), BizException.class);
        assertCode(exception, 40301);
    }

    @Test
    void finishFromPendingAcceptIsRejected() {
        ConsultationOrder order = paid();
        BizException exception = catchThrowableOfType(
                () -> order.finish(2L, true, false, 1, NOW.plusHours(1)), BizException.class);
        assertCode(exception, 40901);
    }

    @Test
    void versionConflictReturns40902WithCurrentVersion() {
        ConsultationOrder order = order();
        BizException exception = catchThrowableOfType(
                () -> order.pay(1L, 1, NOW), BizException.class);
        assertCode(exception, 40902);
        assertThat(exception.getData()).isNotNull();
    }

    @Test
    void reconstituteKeepsAllFields() {
        ConsultationOrder order = ConsultationOrder.reconstitute(100L, "CO202612020001", 1L, 2L,
                DESCRIPTION, new BigDecimal("49.00"), OrderStatus.PENDING_ACCEPT, NOW,
                null, null, null, RefundStatus.NONE, false, 1, NOW, NOW);

        assertThat(order.getId()).isEqualTo(100L);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING_ACCEPT);
        assertThat(order.getVersion()).isEqualTo(1);
    }

    private ConsultationOrder order() {
        return ConsultationOrder.create("CO202612020001", 1L, 2L, DESCRIPTION,
                new BigDecimal("49.00"), NOW);
    }

    private ConsultationOrder paid() {
        ConsultationOrder order = order();
        order.pay(1L, 0, NOW.plusMinutes(5));
        return order;
    }

    private ConsultationOrder inConsultation() {
        ConsultationOrder order = paid();
        order.accept(2L, 1, NOW.plusHours(1));
        return order;
    }

    private void assertCode(Throwable throwable, int code) {
        assertThat(throwable).isInstanceOf(BizException.class);
        assertThat(((BizException) throwable).getCode()).isEqualTo(code);
    }
}
