package com.medicine.platform.consultation.interfaces;

import com.medicine.platform.common.api.ApiResponse;
import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.consultation.application.ConsultationOrderAppService;
import com.medicine.platform.consultation.domain.ConsultationOrder;
import com.medicine.platform.consultation.interfaces.dto.AcceptOrderRequest;
import com.medicine.platform.consultation.interfaces.dto.ConsultationOrderVO;
import com.medicine.platform.consultation.interfaces.dto.CreateConsultationOrderRequest;
import com.medicine.platform.consultation.interfaces.dto.PayOrderRequest;
import com.medicine.platform.consultation.interfaces.dto.RejectOrderRequest;

import jakarta.validation.Valid;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 问诊订单接口。见《API 接口规范》§5.2。
 */
@RestController
@RequestMapping("/api/v1/consultation-orders")
public class ConsultationOrderController {

    private final ConsultationOrderAppService consultationOrderAppService;

    public ConsultationOrderController(ConsultationOrderAppService consultationOrderAppService) {
        this.consultationOrderAppService = consultationOrderAppService;
    }

    /**
     * 患者下单。
     */
    @PostMapping
    public ApiResponse<ConsultationOrderVO> create(@Valid @RequestBody CreateConsultationOrderRequest request,
                                                   @AuthenticationPrincipal CurrentUser currentUser) {
        ConsultationOrder order = consultationOrderAppService.createOrder(
                currentUser, request.doctorId(), request.illnessDescription());
        return ApiResponse.ok(ConsultationOrderVO.from(order));
    }

    /**
     * 患者模拟支付问诊费。
     */
    @PostMapping("/{id}/pay")
    public ApiResponse<ConsultationOrderVO> pay(@PathVariable Long id,
                                                @Valid @RequestBody PayOrderRequest request,
                                                @AuthenticationPrincipal CurrentUser currentUser) {
        ConsultationOrder order = consultationOrderAppService.payOrder(
                currentUser, id, request.password(), request.version());
        return ApiResponse.ok(ConsultationOrderVO.from(order));
    }

    /**
     * 医生接诊。
     */
    @PostMapping("/{id}/accept")
    public ApiResponse<ConsultationOrderVO> accept(@PathVariable Long id,
                                                   @Valid @RequestBody AcceptOrderRequest request,
                                                   @AuthenticationPrincipal CurrentUser currentUser) {
        ConsultationOrder order = consultationOrderAppService.acceptOrder(
                currentUser, id, request.version());
        return ApiResponse.ok(ConsultationOrderVO.from(order));
    }

    /**
     * 医生拒诊。
     */
    @PostMapping("/{id}/reject")
    public ApiResponse<ConsultationOrderVO> reject(@PathVariable Long id,
                                                   @Valid @RequestBody RejectOrderRequest request,
                                                   @AuthenticationPrincipal CurrentUser currentUser) {
        ConsultationOrder order = consultationOrderAppService.rejectOrder(
                currentUser, id, request.version(), request.reason());
        return ApiResponse.ok(ConsultationOrderVO.from(order));
    }
}
