package com.medicine.platform.consultation.domain;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import com.medicine.platform.common.api.ErrorCode;
import com.medicine.platform.common.domain.DomainAssert;
import com.medicine.platform.common.exception.BizException;

import lombok.Getter;

/**
 * 问诊订单聚合根。
 *
 * <p>负责订单状态机与业务不变式：支付时限 30 分钟、接诊时限 24 小时、拒诊必须填理由、
 * 结束问诊必须已有可用处方或勾选无需处方。状态的每一次迁移都要求传入
 * {@code expectedVersion}，与数据库的 {@code WHERE version = ?} 条件更新配合，
 * 保证并发下只有一次成功。</p>
 *
 * <p>本类只依赖 JDK 与 common 的异常/断言，不依赖 Spring、MyBatis，可直接单元测试。</p>
 */
@Getter
public class ConsultationOrder {

    /** 待支付超时时间：30 分钟。 */
    public static final Duration PAYMENT_TIMEOUT = Duration.ofMinutes(30);

    /** 待接诊超时时间：24 小时。 */
    public static final Duration ACCEPT_TIMEOUT = Duration.ofHours(24);

    public static final int REJECT_REASON_MIN_LENGTH = 5;
    public static final int REJECT_REASON_MAX_LENGTH = 255;
    public static final int ILLNESS_MIN_LENGTH = 10;
    public static final int ILLNESS_MAX_LENGTH = 500;

    private Long id;
    private String orderNo;
    private Long patientId;
    private Long doctorId;
    /** 仅供读模型展示，由 Mapper 联表/子查询回填，不参与状态迁移。 */
    private String patientName;
    private String doctorName;
    private String illnessDescription;
    private BigDecimal consultationFee;
    private OrderStatus status;
    private LocalDateTime paidAt;
    private LocalDateTime acceptedAt;
    private LocalDateTime completedAt;
    private String cancelReason;
    private RefundStatus refundStatus;
    private boolean noPrescription;
    private int version;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    private ConsultationOrder() {
    }

    /**
     * 创建待支付订单。订单号由应用层生成，领域层只校验格式长度。
     */
    public static ConsultationOrder create(String orderNo, Long patientId, Long doctorId,
                                           String illnessDescription, BigDecimal consultationFee,
                                           LocalDateTime now) {
        DomainAssert.positive(patientId, "患者");
        DomainAssert.positive(doctorId, "医生");
        Objects.requireNonNull(now, "now");
        if (patientId.equals(doctorId)) {
            throw DomainAssert.invalid("患者与医生不能为同一人");
        }

        ConsultationOrder order = new ConsultationOrder();
        order.orderNo = DomainAssert.text(orderNo, "订单号", 1, 32);
        order.patientId = patientId;
        order.doctorId = doctorId;
        order.illnessDescription = DomainAssert.text(illnessDescription, "病情描述",
                ILLNESS_MIN_LENGTH, ILLNESS_MAX_LENGTH);
        order.consultationFee = DomainAssert.money(consultationFee, "问诊费");
        order.status = OrderStatus.PENDING_PAYMENT;
        order.refundStatus = RefundStatus.NONE;
        order.noPrescription = false;
        order.version = 0;
        order.createdAt = now;
        order.updatedAt = now;
        return order;
    }

    /**
     * 为新建订单补充读模型展示名（不落库，不参与业务规则）。
     */
    public void attachDisplayNames(String patientName, String doctorName) {
        this.patientName = patientName;
        this.doctorName = doctorName;
    }

    /**
     * 由仓储在插入后回填数据库生成的主键，供同事务内的首条消息使用。
     */
    public void assignId(Long id) {
        this.id = id;
    }

    /**
     * 从数据库重建聚合。仅供 infrastructure 层的仓储实现使用，不执行状态迁移校验。
     */
    public static ConsultationOrder reconstitute(Long id, String orderNo, Long patientId, Long doctorId,
                                                 String illnessDescription, BigDecimal consultationFee,
                                                 OrderStatus status, LocalDateTime paidAt,
                                                 LocalDateTime acceptedAt, LocalDateTime completedAt,
                                                 String cancelReason, RefundStatus refundStatus,
                                                 boolean noPrescription, int version,
                                                 LocalDateTime createdAt, LocalDateTime updatedAt) {
        ConsultationOrder order = new ConsultationOrder();
        order.id = id;
        order.orderNo = orderNo;
        order.patientId = patientId;
        order.doctorId = doctorId;
        order.illnessDescription = illnessDescription;
        order.consultationFee = consultationFee;
        order.status = Objects.requireNonNull(status, "status");
        order.paidAt = paidAt;
        order.acceptedAt = acceptedAt;
        order.completedAt = completedAt;
        order.cancelReason = cancelReason;
        order.refundStatus = Objects.requireNonNull(refundStatus, "refundStatus");
        order.noPrescription = noPrescription;
        order.version = version;
        order.createdAt = createdAt;
        order.updatedAt = updatedAt;
        return order;
    }

    /**
     * 患者支付问诊费：待支付 → 待接诊。
     */
    public void pay(Long patientId, int expectedVersion, LocalDateTime now) {
        Objects.requireNonNull(now, "now");
        assertPatient(patientId);
        requireStatus(OrderStatus.PENDING_PAYMENT, "支付");
        assertVersion(expectedVersion);
        if (now.isAfter(createdAt.plus(PAYMENT_TIMEOUT))) {
            throw conflict("订单已超过 30 分钟支付时限，请重新下单");
        }
        this.paidAt = now;
        this.status = OrderStatus.PENDING_ACCEPT;
        touch(now);
    }

    /**
     * 医生接诊：待接诊 → 问诊中。
     */
    public void accept(Long doctorId, int expectedVersion, LocalDateTime now) {
        Objects.requireNonNull(now, "now");
        assertDoctor(doctorId);
        requireStatus(OrderStatus.PENDING_ACCEPT, "接诊");
        assertVersion(expectedVersion);
        if (paidAt == null) {
            throw conflict("订单缺少支付时间，不能接诊");
        }
        if (now.isAfter(paidAt.plus(ACCEPT_TIMEOUT))) {
            throw conflict("订单已超过 24 小时接诊时限，不能接诊");
        }
        this.status = OrderStatus.IN_CONSULTATION;
        this.acceptedAt = now;
        touch(now);
    }

    /**
     * 医生拒诊：待接诊 → 已取消，已支付订单进入待退款状态。
     */
    public void reject(Long doctorId, String reason, int expectedVersion, LocalDateTime now) {
        Objects.requireNonNull(now, "now");
        assertDoctor(doctorId);
        requireStatus(OrderStatus.PENDING_ACCEPT, "拒诊");
        assertVersion(expectedVersion);
        String normalizedReason = DomainAssert.text(reason, "拒诊理由",
                REJECT_REASON_MIN_LENGTH, REJECT_REASON_MAX_LENGTH);
        this.status = OrderStatus.CANCELLED;
        this.cancelReason = normalizedReason;
        this.refundStatus = paidAt == null ? RefundStatus.NONE : RefundStatus.PENDING;
        touch(now);
    }

    /**
     * 管理员确认退款完成：已取消且待退款 → 已退款。
     *
     * <p>本期不接真实支付通道；由 S4 管理员在退款登记完成后调用。</p>
     */
    public void markRefunded(int expectedVersion, LocalDateTime now) {
        Objects.requireNonNull(now, "now");
        requireStatus(OrderStatus.CANCELLED, "确认退款");
        assertVersion(expectedVersion);
        if (refundStatus != RefundStatus.PENDING) {
            throw conflict("当前订单没有待退款记录");
        }
        this.refundStatus = RefundStatus.REFUNDED;
        touch(now);
    }

    /**
     * 患者取消订单：待支付 / 待接诊 → 已取消，已支付订单进入待退款。
     */
    public void cancelByPatient(Long patientId, String reason, int expectedVersion, LocalDateTime now) {
        Objects.requireNonNull(now, "now");
        assertPatient(patientId);
        if (status != OrderStatus.PENDING_PAYMENT && status != OrderStatus.PENDING_ACCEPT) {
            throw conflict("当前订单状态为「" + status.getLabel() + "」，不能取消");
        }
        assertVersion(expectedVersion);
        String normalizedReason = DomainAssert.optionalText(reason, "取消原因", 255);
        this.status = OrderStatus.CANCELLED;
        this.cancelReason = normalizedReason == null ? "患者取消" : normalizedReason;
        this.refundStatus = paidAt == null ? RefundStatus.NONE : RefundStatus.PENDING;
        touch(now);
    }

    /**
     * 定时任务取消超时订单：待支付超过 30 分钟，或待接诊超过 24 小时。
     */
    public void cancelBySystem(String reason, int expectedVersion, LocalDateTime now) {
        Objects.requireNonNull(now, "now");
        if (status != OrderStatus.PENDING_PAYMENT && status != OrderStatus.PENDING_ACCEPT) {
            throw conflict("当前订单状态为「" + status.getLabel() + "」，不能由系统取消");
        }
        assertVersion(expectedVersion);
        if (status == OrderStatus.PENDING_PAYMENT && !now.isAfter(createdAt.plus(PAYMENT_TIMEOUT))) {
            throw conflict("订单尚未超过 30 分钟支付时限");
        }
        if (status == OrderStatus.PENDING_ACCEPT
                && (paidAt == null || !now.isAfter(paidAt.plus(ACCEPT_TIMEOUT)))) {
            throw conflict("订单尚未超过 24 小时接诊时限");
        }
        String normalizedReason = DomainAssert.optionalText(reason, "取消原因", 255);
        this.status = OrderStatus.CANCELLED;
        this.cancelReason = normalizedReason == null ? "系统超时取消" : normalizedReason;
        this.refundStatus = paidAt == null ? RefundStatus.NONE : RefundStatus.PENDING;
        touch(now);
    }

    /**
     * 医生结束问诊：问诊中 → 已完成。
     *
     * @param hasPrescriptionForFinish 是否已存在待核销或已核销处方，由 application 层通过
     *                                 {@code PrescriptionLookupPort} 查询后传入
     */
    public void finish(Long doctorId, boolean noPrescription, boolean hasPrescriptionForFinish,
                       int expectedVersion, LocalDateTime now) {
        Objects.requireNonNull(now, "now");
        assertDoctor(doctorId);
        requireStatus(OrderStatus.IN_CONSULTATION, "结束问诊");
        assertVersion(expectedVersion);
        if (noPrescription && hasPrescriptionForFinish) {
            throw conflict("已有可用处方，不能同时勾选无需处方");
        }
        if (!noPrescription && !hasPrescriptionForFinish) {
            throw conflict("结束问诊前需存在待核销/已核销处方，或勾选无需处方");
        }
        this.noPrescription = noPrescription;
        this.status = OrderStatus.COMPLETED;
        this.completedAt = now;
        touch(now);
    }

    private void touch(LocalDateTime now) {
        this.updatedAt = Objects.requireNonNull(now, "now");
        this.version++;
    }

    private void assertVersion(int expectedVersion) {
        if (version != expectedVersion) {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("currentStatus", status.name());
            data.put("currentVersion", version);
            data.put("expectedVersion", expectedVersion);
            throw new BizException(ErrorCode.VERSION_CONFLICT.getCode(),
                    "订单已被其他操作修改，请刷新后重试", data);
        }
    }

    private void assertPatient(Long patientId) {
        if (!Objects.equals(this.patientId, patientId)) {
            throw DomainAssert.forbidden("只能操作自己的问诊订单");
        }
    }

    private void assertDoctor(Long doctorId) {
        if (!Objects.equals(this.doctorId, doctorId)) {
            throw DomainAssert.forbidden("只能操作自己接诊的问诊订单");
        }
    }

    private void requireStatus(OrderStatus expected, String action) {
        if (status != expected) {
            throw conflict("当前订单状态为「" + status.getLabel() + "」，不能" + action);
        }
    }

    private BizException conflict(String message) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("currentStatus", status.name());
        data.put("currentVersion", version);
        return new BizException(ErrorCode.CONFLICT.getCode(), message, data);
    }
}
