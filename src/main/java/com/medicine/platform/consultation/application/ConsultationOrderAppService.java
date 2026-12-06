package com.medicine.platform.consultation.application;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ThreadLocalRandom;

import com.medicine.platform.catalog.domain.DoctorProfile;
import com.medicine.platform.catalog.domain.DoctorProfileRepository;
import com.medicine.platform.common.api.ErrorCode;
import com.medicine.platform.common.exception.BizException;
import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.common.security.Role;
import com.medicine.platform.consultation.domain.ConsultationOrder;
import com.medicine.platform.consultation.domain.OrderRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 问诊订单应用服务：编排下单用例，状态迁移仍由领域聚合负责。
 */
@Service
public class ConsultationOrderAppService {

    private static final DateTimeFormatter ORDER_NO_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final OrderRepository orderRepository;
    private final DoctorProfileRepository doctorProfileRepository;

    public ConsultationOrderAppService(OrderRepository orderRepository,
                                       DoctorProfileRepository doctorProfileRepository) {
        this.orderRepository = orderRepository;
        this.doctorProfileRepository = doctorProfileRepository;
    }

    /**
     * 患者下单：校验角色与医生在线状态，按医生问诊价快照生成待支付订单。
     */
    @Transactional
    public ConsultationOrder createOrder(CurrentUser currentUser, Long doctorId, String illnessDescription) {
        if (currentUser.role() != Role.PATIENT) {
            throw new BizException(ErrorCode.FORBIDDEN.getCode(), "仅患者可下单");
        }
        DoctorProfile doctor = doctorProfileRepository.findByUserId(doctorId)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND.getCode(), "医生不存在"));
        if (!doctor.isOnline()) {
            throw new BizException(ErrorCode.CONFLICT.getCode(), "医生当前不在线");
        }
        BigDecimal fee = doctor.getConsultationFee();
        LocalDateTime now = LocalDateTime.now();
        ConsultationOrder order = ConsultationOrder.create(
                generateOrderNo(now), currentUser.userId(), doctorId, illnessDescription, fee, now);
        orderRepository.insert(order);
        return order;
    }

    private String generateOrderNo(LocalDateTime now) {
        String timestamp = now.format(ORDER_NO_TIME);
        int suffix = ThreadLocalRandom.current().nextInt(10000);
        return "ORD" + timestamp + String.format("%04d", suffix);
    }
}
