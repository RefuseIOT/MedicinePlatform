package com.medicine.platform.consultation.application;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import com.medicine.platform.catalog.domain.DoctorProfile;
import com.medicine.platform.catalog.domain.DoctorProfileRepository;
import com.medicine.platform.common.audit.AuditPort;
import com.medicine.platform.common.audit.OperationLog;
import com.medicine.platform.common.audit.OperationResult;
import com.medicine.platform.common.api.ErrorCode;
import com.medicine.platform.common.exception.BizException;
import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.common.security.Role;
import com.medicine.platform.consultation.domain.ConsultationOrder;
import com.medicine.platform.consultation.domain.OrderRepository;
import com.medicine.platform.consultation.domain.OrderStatus;
import com.medicine.platform.identity.domain.User;
import com.medicine.platform.identity.domain.UserRepository;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 问诊订单应用服务：编排下单与支付用例，状态迁移仍由领域聚合负责。
 *
 * <p>订单不属于当前用户时统一抛 403/40301（ADR-012）：查询一律带归属条件
 * （{@code findByIdAndPatientId} / {@code findByIdAndDoctorId}），查不到即视为越权，
 * 不区分「别人的订单」与「订单不存在」，避免用订单号探测资源。</p>
 */
@Service
public class ConsultationOrderAppService {

    private static final DateTimeFormatter ORDER_NO_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final OrderRepository orderRepository;
    private final DoctorProfileRepository doctorProfileRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final PrescriptionLookupPort prescriptionLookupPort;
    private final AuditPort auditPort;

    public ConsultationOrderAppService(OrderRepository orderRepository,
                                       DoctorProfileRepository doctorProfileRepository,
                                       UserRepository userRepository,
                                       PasswordEncoder passwordEncoder,
                                       PrescriptionLookupPort prescriptionLookupPort,
                                       AuditPort auditPort) {
        this.orderRepository = orderRepository;
        this.doctorProfileRepository = doctorProfileRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.prescriptionLookupPort = prescriptionLookupPort;
        this.auditPort = auditPort;
    }

    /**
     * 患者下单：校验角色与医生在线状态，按医生问诊价快照生成待支付订单。
     */
    // 等待患者行锁后必须读到先行请求已提交的订单，不能沿用查询医生时的快照。
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ConsultationOrder createOrder(CurrentUser currentUser, Long doctorId, String illnessDescription) {
        if (currentUser.role() != Role.PATIENT) {
            throw new BizException(ErrorCode.FORBIDDEN.getCode(), "仅患者可下单");
        }
        DoctorProfile doctor = doctorProfileRepository.findByUserId(doctorId)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND.getCode(), "医生不存在"));
        if (!doctor.isOnline()) {
            throw new BizException(ErrorCode.CONFLICT.getCode(), "医生当前不在线");
        }
        // 目录会过滤停用医生，但直接传 doctorId 时仍必须校验账号状态，不能只信 online_status。
        User doctorUser = userRepository.findById(doctorId)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND.getCode(), "医生不存在"));
        if (doctorUser.getRole() != Role.DOCTOR
                || doctorUser.getStatus() != com.medicine.platform.identity.domain.UserStatus.ACTIVE) {
            throw new BizException(ErrorCode.CONFLICT.getCode(), "医生当前不可接诊");
        }
        BigDecimal fee = doctor.getConsultationFee();
        LocalDateTime now = LocalDateTime.now();
        ConsultationOrder order = ConsultationOrder.create(
                generateOrderNo(now), currentUser.userId(), doctorId, illnessDescription, fee, now);
        order.attachDisplayNames(currentUser.name(), doctorUser.getName());
        if (orderRepository.hasActiveOrderForUpdate(currentUser.userId(), doctorId)) {
            throw new BizException(ErrorCode.DUPLICATE_OPERATION.getCode(),
                    "您与该医生已有未结束的问诊，请到“我的问诊”查看");
        }
        Long orderId = orderRepository.insert(order);
        order.assignId(orderId);
        auditOrder("ORDER_CREATE", currentUser, order.getId(), null);
        return order;
    }

    /**
     * 患者模拟支付：校验登录密码后，将待支付订单迁移为待接诊。
     */
    @Transactional
    public ConsultationOrder payOrder(CurrentUser currentUser, Long orderId, String password, int version) {
        if (currentUser.role() != Role.PATIENT) {
            throw new BizException(ErrorCode.FORBIDDEN.getCode(), "仅患者可支付");
        }
        Long patientId = currentUser.userId();
        ConsultationOrder order = orderRepository.findByIdAndPatientId(orderId, patientId)
                .orElseThrow(BizException::accessDenied);
        User user = userRepository.findById(patientId)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND.getCode(), "当前登录用户不存在"));
        if (!passwordEncoder.matches(password, user.getPassword())) {
            throw new BizException(ErrorCode.WRONG_PASSWORD);
        }
        order.pay(patientId, version, LocalDateTime.now());
        if (!orderRepository.updateWithVersion(order, OrderStatus.PENDING_PAYMENT, version)) {
            throw new BizException(ErrorCode.VERSION_CONFLICT);
        }
        auditOrder("ORDER_PAY", currentUser, orderId,
                fromTo(OrderStatus.PENDING_PAYMENT.name(), OrderStatus.PENDING_ACCEPT.name()));
        return order;
    }

    /**
     * 医生接诊：将待接诊订单迁移为问诊中。
     */
    @Transactional
    public ConsultationOrder acceptOrder(CurrentUser currentUser, Long orderId, int version) {
        if (currentUser.role() != Role.DOCTOR) {
            throw new BizException(ErrorCode.FORBIDDEN.getCode(), "仅医生可接诊");
        }
        Long doctorId = currentUser.userId();
        ConsultationOrder order = orderRepository.findByIdAndDoctorId(orderId, doctorId)
                .orElseThrow(BizException::accessDenied);
        order.accept(doctorId, version, LocalDateTime.now());
        if (!orderRepository.updateWithVersion(order, OrderStatus.PENDING_ACCEPT, version)) {
            throw new BizException(ErrorCode.VERSION_CONFLICT);
        }
        auditOrder("ORDER_ACCEPT", currentUser, orderId,
                fromTo(OrderStatus.PENDING_ACCEPT.name(), OrderStatus.IN_CONSULTATION.name()));
        return order;
    }

    /**
     * 医生拒诊：将待接诊订单取消，已支付订单进入待退款。
     */
    @Transactional
    public ConsultationOrder rejectOrder(CurrentUser currentUser, Long orderId, int version, String reason) {
        if (currentUser.role() != Role.DOCTOR) {
            throw new BizException(ErrorCode.FORBIDDEN.getCode(), "仅医生可拒诊");
        }
        int length = reason == null ? 0 : reason.trim().length();
        if (length < ConsultationOrder.REJECT_REASON_MIN_LENGTH
                || length > ConsultationOrder.REJECT_REASON_MAX_LENGTH) {
            throw new BizException(ErrorCode.BAD_REQUEST.getCode(), "拒诊理由长度需在 "
                    + ConsultationOrder.REJECT_REASON_MIN_LENGTH + "～" + ConsultationOrder.REJECT_REASON_MAX_LENGTH + " 字之间");
        }
        Long doctorId = currentUser.userId();
        ConsultationOrder order = orderRepository.findByIdAndDoctorId(orderId, doctorId)
                .orElseThrow(BizException::accessDenied);
        order.reject(doctorId, reason, version, LocalDateTime.now());
        if (!orderRepository.updateWithVersion(order, OrderStatus.PENDING_ACCEPT, version)) {
            throw new BizException(ErrorCode.VERSION_CONFLICT);
        }
        Map<String, Object> reasonDetail = new LinkedHashMap<>();
        reasonDetail.put("reason", order.getCancelReason());
        auditOrder("ORDER_REJECT", currentUser, orderId, reasonDetail);
        return order;
    }

    /**
     * 查询接诊医生名下订单的处方结束条件。
     */
    public PrescriptionCompletionStatus getPrescriptionCompletionStatus(CurrentUser currentUser, Long orderId) {
        if (currentUser.role() != Role.DOCTOR) {
            throw new BizException(ErrorCode.FORBIDDEN);
        }
        orderRepository.findByIdAndDoctorId(orderId, currentUser.userId())
                .orElseThrow(BizException::accessDenied);
        return prescriptionLookupPort.getCompletionStatus(orderId, LocalDateTime.now());
    }

    /** 医生结束问诊。 */
    @Transactional
    public ConsultationOrder endOrder(CurrentUser currentUser, Long orderId, boolean noPrescription, int version) {
        if (currentUser.role() != Role.DOCTOR) {
            throw new BizException(ErrorCode.FORBIDDEN.getCode(), "仅医生可结束问诊");
        }
        Long doctorId = currentUser.userId();
        ConsultationOrder order = orderRepository.findByIdAndDoctorIdForUpdate(orderId, doctorId)
                .orElseThrow(BizException::accessDenied);
        LocalDateTime now = LocalDateTime.now();
        boolean hasUsablePrescription = false;
        if (order.getStatus() == OrderStatus.IN_CONSULTATION) {
            PrescriptionCompletionStatus completion = prescriptionLookupPort.getCompletionStatus(orderId, now);
            if (!completion.blockingPrescriptions().isEmpty()) {
                throw new BizException(ErrorCode.CONFLICT.getCode(),
                        "存在待提交、待审核或已驳回的处方，请先处理处方后再结束问诊");
            }
            hasUsablePrescription = completion.usablePrescription() != null;
        }
        order.finish(doctorId, noPrescription, hasUsablePrescription, version, now);
        if (!orderRepository.updateWithVersion(order, OrderStatus.IN_CONSULTATION, version)) {
            throw new BizException(ErrorCode.VERSION_CONFLICT);
        }
        Map<String, Object> endDetail = new LinkedHashMap<>();
        endDetail.put("noPrescription", noPrescription);
        auditOrder("ORDER_END", currentUser, orderId, endDetail);
        return order;
    }

    /**
     * 患者取消订单：待支付 / 待接诊订单置为已取消。
     */
    @Transactional
    public ConsultationOrder cancelOrder(CurrentUser currentUser, Long orderId, String reason, int version) {
        if (currentUser.role() != Role.PATIENT) {
            throw new BizException(ErrorCode.FORBIDDEN.getCode(), "仅患者可取消订单");
        }
        Long patientId = currentUser.userId();
        ConsultationOrder order = orderRepository.findByIdAndPatientId(orderId, patientId)
                .orElseThrow(BizException::accessDenied);
        OrderStatus beforeStatus = order.getStatus();
        order.cancelByPatient(patientId, reason, version, LocalDateTime.now());
        if (!orderRepository.updateWithVersion(order, beforeStatus, version)) {
            throw new BizException(ErrorCode.VERSION_CONFLICT);
        }
        auditOrder("ORDER_CANCEL", currentUser, orderId, null);
        return order;
    }

    /**
     * 管理员退款登记：拒诊或超时取消后，把「待退款」订单置为「已退款」。
     *
     * <p>本期不接真实支付通道，退钱在线下完成，管理员用本接口把账目收口；
     * 因此用 {@code findById} 全量查（管理员本身有全量可见性），查不到返回 404。</p>
     */
    @Transactional
    public ConsultationOrder refundOrder(CurrentUser currentUser, Long orderId, int version) {
        if (currentUser.role() != Role.ADMIN) {
            throw new BizException(ErrorCode.FORBIDDEN.getCode(), "仅管理员可确认退款");
        }
        ConsultationOrder order = orderRepository.findById(orderId)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND.getCode(), "订单不存在"));
        order.markRefunded(version, LocalDateTime.now());
        if (!orderRepository.updateWithVersion(order, OrderStatus.CANCELLED, version)) {
            throw new BizException(ErrorCode.VERSION_CONFLICT);
        }
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("refundStatus", order.getRefundStatus().name());
        auditOrder("ORDER_REFUND", currentUser, orderId, detail);
        return order;
    }

    private String generateOrderNo(LocalDateTime now) {
        String timestamp = now.format(ORDER_NO_TIME);
        int suffix = ThreadLocalRandom.current().nextInt(10000);
        return "ORD" + timestamp + String.format("%04d", suffix);
    }

    private void auditOrder(String action, CurrentUser currentUser, Long orderId,
                            Map<String, Object> detail) {
        auditPort.record(new OperationLog(null, null, currentUser.userId(), currentUser.role().name(),
                action, "ORDER", orderId, OperationResult.SUCCESS, null, null, detail,
                LocalDateTime.now()));
    }

    private Map<String, Object> fromTo(String from, String to) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("from", from);
        detail.put("to", to);
        return detail;
    }
}
