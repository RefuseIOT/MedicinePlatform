package com.medicine.platform.prescription.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Set;

import org.junit.jupiter.api.Test;

import com.medicine.platform.common.exception.BizException;

/**
 * 处方状态机白名单测试：覆盖 T1～T9 与非法迁移。
 */
class PrescriptionStateMachineTest {

    @Test
    void shouldMapAllNineLegalTransitions() {
        assertThat(PrescriptionStateMachine.next(PrescriptionStatus.DRAFT, PrescriptionAction.SUBMIT))
                .isEqualTo(PrescriptionStatus.PENDING_REVIEW);
        assertThat(PrescriptionStateMachine.next(PrescriptionStatus.PENDING_REVIEW, PrescriptionAction.WITHDRAW))
                .isEqualTo(PrescriptionStatus.DRAFT);
        assertThat(PrescriptionStateMachine.next(PrescriptionStatus.PENDING_REVIEW, PrescriptionAction.APPROVE))
                .isEqualTo(PrescriptionStatus.PENDING_DISPENSING);
        assertThat(PrescriptionStateMachine.next(PrescriptionStatus.PENDING_REVIEW, PrescriptionAction.REJECT))
                .isEqualTo(PrescriptionStatus.REJECTED);
        assertThat(PrescriptionStateMachine.next(PrescriptionStatus.REJECTED, PrescriptionAction.RESUBMIT))
                .isEqualTo(PrescriptionStatus.PENDING_REVIEW);
        assertThat(PrescriptionStateMachine.next(PrescriptionStatus.REJECTED, PrescriptionAction.ABANDON))
                .isEqualTo(PrescriptionStatus.CANCELLED);
        assertThat(PrescriptionStateMachine.next(PrescriptionStatus.DRAFT, PrescriptionAction.DISCARD))
                .isEqualTo(PrescriptionStatus.CANCELLED);
        assertThat(PrescriptionStateMachine.next(PrescriptionStatus.PENDING_DISPENSING, PrescriptionAction.DISPENSE))
                .isEqualTo(PrescriptionStatus.DISPENSED);
        assertThat(PrescriptionStateMachine.next(PrescriptionStatus.PENDING_DISPENSING, PrescriptionAction.EXPIRE))
                .isEqualTo(PrescriptionStatus.CANCELLED);
    }

    @Test
    void shouldExposeAllowedActionsPerStatus() {
        assertThat(PrescriptionStateMachine.actionsFrom(PrescriptionStatus.DRAFT))
                .containsExactlyInAnyOrder(PrescriptionAction.SUBMIT, PrescriptionAction.DISCARD);
        assertThat(PrescriptionStateMachine.actionsFrom(PrescriptionStatus.PENDING_REVIEW))
                .containsExactlyInAnyOrder(PrescriptionAction.WITHDRAW, PrescriptionAction.APPROVE,
                        PrescriptionAction.REJECT);
        assertThat(PrescriptionStateMachine.actionsFrom(PrescriptionStatus.REJECTED))
                .containsExactlyInAnyOrder(PrescriptionAction.RESUBMIT, PrescriptionAction.ABANDON);
        assertThat(PrescriptionStateMachine.actionsFrom(PrescriptionStatus.PENDING_DISPENSING))
                .containsExactlyInAnyOrder(PrescriptionAction.DISPENSE, PrescriptionAction.EXPIRE);
        assertThat(PrescriptionStateMachine.actionsFrom(PrescriptionStatus.DISPENSED)).isEmpty();
        assertThat(PrescriptionStateMachine.actionsFrom(PrescriptionStatus.CANCELLED)).isEmpty();
    }

    @Test
    void shouldRejectIllegalTransitionsWith40901() {
        assertIllegal(PrescriptionStatus.DRAFT, PrescriptionAction.APPROVE);
        assertIllegal(PrescriptionStatus.DRAFT, PrescriptionAction.DISPENSE);
        assertIllegal(PrescriptionStatus.PENDING_REVIEW, PrescriptionAction.SUBMIT);
        assertIllegal(PrescriptionStatus.PENDING_REVIEW, PrescriptionAction.RESUBMIT);
        assertIllegal(PrescriptionStatus.REJECTED, PrescriptionAction.APPROVE);
        assertIllegal(PrescriptionStatus.PENDING_DISPENSING, PrescriptionAction.REJECT);
        assertIllegal(PrescriptionStatus.DISPENSED, PrescriptionAction.DISPENSE);
        assertIllegal(PrescriptionStatus.DISPENSED, PrescriptionAction.EXPIRE);
        assertIllegal(PrescriptionStatus.CANCELLED, PrescriptionAction.SUBMIT);
    }

    @Test
    void shouldNotTransitionFromTerminalStatus() {
        for (PrescriptionStatus terminal : Set.of(PrescriptionStatus.DISPENSED, PrescriptionStatus.CANCELLED)) {
            for (PrescriptionAction action : PrescriptionAction.values()) {
                assertThat(PrescriptionStateMachine.canTransition(terminal, action)).isFalse();
            }
        }
    }

    @Test
    void shouldRejectNullArguments() {
        assertThatThrownBy(() -> PrescriptionStateMachine.next(null, PrescriptionAction.SUBMIT))
                .isInstanceOf(BizException.class)
                .satisfies(e -> assertThat(((BizException) e).getCode()).isEqualTo(40901));
        assertThatThrownBy(() -> PrescriptionStateMachine.next(PrescriptionStatus.DRAFT, null))
                .isInstanceOf(BizException.class)
                .satisfies(e -> assertThat(((BizException) e).getCode()).isEqualTo(40901));
    }

    private void assertIllegal(PrescriptionStatus from, PrescriptionAction action) {
        assertThat(PrescriptionStateMachine.canTransition(from, action)).isFalse();
        assertThatThrownBy(() -> PrescriptionStateMachine.next(from, action))
                .isInstanceOf(BizException.class)
                .satisfies(e -> assertThat(((BizException) e).getCode()).isEqualTo(40901));
    }
}
