package com.medicine.platform.prescription.domain;

import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import com.medicine.platform.common.api.ErrorCode;
import com.medicine.platform.common.exception.BizException;

/**
 * 处方状态机：迁移白名单的唯一权威实现。
 *
 * <p>9 条迁移（T1～T9）：</p>
 * <pre>
 * DRAFT             --SUBMIT(T1)-->    PENDING_REVIEW
 * PENDING_REVIEW    --WITHDRAW(T2)-->  DRAFT
 * PENDING_REVIEW    --APPROVE(T3)-->   PENDING_DISPENSING
 * PENDING_REVIEW    --REJECT(T4)-->    REJECTED
 * REJECTED          --RESUBMIT(T5)-->  PENDING_REVIEW
 * REJECTED          --ABANDON(T6)-->   CANCELLED
 * DRAFT             --DISCARD(T7)-->   CANCELLED
 * PENDING_DISPENSING--DISPENSE(T8)-->  DISPENSED
 * PENDING_DISPENSING--EXPIRE(T9)-->    CANCELLED
 * </pre>
 *
 * <p>白名单之外的迁移一律返回 40901（业务码），由 application 层转换为 HTTP 409。</p>
 */
public final class PrescriptionStateMachine {

    private static final Map<PrescriptionStatus, Map<PrescriptionAction, PrescriptionStatus>> TRANSITIONS;

    static {
        Map<PrescriptionStatus, Map<PrescriptionAction, PrescriptionStatus>> transitions =
                new EnumMap<>(PrescriptionStatus.class);
        transitions.put(PrescriptionStatus.DRAFT, Map.of(
                PrescriptionAction.SUBMIT, PrescriptionStatus.PENDING_REVIEW,
                PrescriptionAction.DISCARD, PrescriptionStatus.CANCELLED));
        transitions.put(PrescriptionStatus.PENDING_REVIEW, Map.of(
                PrescriptionAction.WITHDRAW, PrescriptionStatus.DRAFT,
                PrescriptionAction.APPROVE, PrescriptionStatus.PENDING_DISPENSING,
                PrescriptionAction.REJECT, PrescriptionStatus.REJECTED));
        transitions.put(PrescriptionStatus.REJECTED, Map.of(
                PrescriptionAction.RESUBMIT, PrescriptionStatus.PENDING_REVIEW,
                PrescriptionAction.ABANDON, PrescriptionStatus.CANCELLED));
        transitions.put(PrescriptionStatus.PENDING_DISPENSING, Map.of(
                PrescriptionAction.DISPENSE, PrescriptionStatus.DISPENSED,
                PrescriptionAction.EXPIRE, PrescriptionStatus.CANCELLED));
        TRANSITIONS = Collections.unmodifiableMap(transitions);
    }

    private PrescriptionStateMachine() {
    }

    /**
     * 计算目标状态；迁移非法时抛出 40901。
     */
    public static PrescriptionStatus next(PrescriptionStatus from, PrescriptionAction action) {
        if (from == null || action == null) {
            throw new BizException(ErrorCode.CONFLICT.getCode(), "处方状态与动作不能为空");
        }
        Map<PrescriptionAction, PrescriptionStatus> actions = TRANSITIONS.get(from);
        PrescriptionStatus target = actions == null ? null : actions.get(action);
        if (target == null) {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("currentStatus", from.name());
            data.put("action", action.name());
            throw new BizException(ErrorCode.CONFLICT.getCode(),
                    "处方当前状态「" + from.getLabel() + "」不允许执行「" + action.getLabel() + "」",
                    data);
        }
        return target;
    }

    public static boolean canTransition(PrescriptionStatus from, PrescriptionAction action) {
        Map<PrescriptionAction, PrescriptionStatus> actions = TRANSITIONS.get(from);
        return actions != null && actions.containsKey(action);
    }

    /**
     * 当前状态下允许的动作集合，用于接口返回可用操作按钮。
     */
    public static Set<PrescriptionAction> actionsFrom(PrescriptionStatus from) {
        Map<PrescriptionAction, PrescriptionStatus> actions = TRANSITIONS.get(from);
        return actions == null ? Set.of() : Set.copyOf(actions.keySet());
    }

    /**
     * 断言迁移合法，等价于 {@link #next} 的校验部分。
     */
    public static void assertTransition(PrescriptionStatus from, PrescriptionAction action) {
        next(from, action);
    }
}
