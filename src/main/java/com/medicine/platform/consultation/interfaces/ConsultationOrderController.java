package com.medicine.platform.consultation.interfaces;

import java.util.List;

import com.medicine.platform.common.api.ApiResponse;
import com.medicine.platform.common.api.PageResponse;
import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.consultation.application.ConsultationOrderAppService;
import com.medicine.platform.consultation.application.ConsultationOrderQueryService;
import com.medicine.platform.consultation.application.PrescriptionCompletionStatus;
import com.medicine.platform.consultation.application.RefundSummary;
import com.medicine.platform.consultation.domain.ConsultationOrder;
import com.medicine.platform.consultation.domain.RefundStatus;
import com.medicine.platform.consultation.interfaces.dto.AcceptOrderRequest;
import com.medicine.platform.consultation.interfaces.dto.CancelOrderRequest;
import com.medicine.platform.consultation.interfaces.dto.ConsultationOrderVO;
import com.medicine.platform.consultation.interfaces.dto.CreateConsultationOrderRequest;
import com.medicine.platform.consultation.interfaces.dto.EndOrderRequest;
import com.medicine.platform.consultation.interfaces.dto.PayOrderRequest;
import com.medicine.platform.consultation.interfaces.dto.RefundOrderRequest;
import com.medicine.platform.consultation.interfaces.dto.RejectOrderRequest;

import jakarta.validation.Valid;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 问诊订单接口。见《API 接口规范》§5.2。
 */
@RestController
@RequestMapping("/api/v1/consultation-orders")
public class ConsultationOrderController {

    private final ConsultationOrderAppService consultationOrderAppService;
    private final ConsultationOrderQueryService consultationOrderQueryService;

    public ConsultationOrderController(ConsultationOrderAppService consultationOrderAppService,
                                       ConsultationOrderQueryService consultationOrderQueryService) {
        this.consultationOrderAppService = consultationOrderAppService;
        this.consultationOrderQueryService = consultationOrderQueryService;
    }

    /**
     * 分页查询订单。
     */
    @GetMapping
    public ApiResponse<PageResponse<ConsultationOrderVO>> list(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal CurrentUser currentUser) {
        PageResponse<ConsultationOrder> result = consultationOrderQueryService.listOrders(
                currentUser, status, page, size);
        List<ConsultationOrderVO> items = result.items().stream()
                .map(ConsultationOrderVO::from)
                .toList();
        return ApiResponse.ok(PageResponse.of(items, result.page(), result.size(), result.total()));
    }

    /**
     * 查询订单详情。
     */
    @GetMapping("/{id}")
    public ApiResponse<ConsultationOrderVO> get(@PathVariable Long id,
                                                @AuthenticationPrincipal CurrentUser currentUser) {
        return ApiResponse.ok(ConsultationOrderVO.from(
                consultationOrderQueryService.getOrder(currentUser, id)));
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
    @PostMapping("/{id}/refuse")
    public ApiResponse<ConsultationOrderVO> reject(@PathVariable Long id,
                                                   @Valid @RequestBody RejectOrderRequest request,
                                                   @AuthenticationPrincipal CurrentUser currentUser) {
        ConsultationOrder order = consultationOrderAppService.rejectOrder(
                currentUser, id, request.version(), request.reason());
        return ApiResponse.ok(ConsultationOrderVO.from(order));
    }

    @GetMapping("/{id}/prescription-completion-status")
    public ApiResponse<PrescriptionCompletionStatus> getPrescriptionCompletionStatus(
            @PathVariable Long id, @AuthenticationPrincipal CurrentUser currentUser) {
        return ApiResponse.ok(consultationOrderAppService.getPrescriptionCompletionStatus(currentUser, id));
    }

    /**
     * 医生结束问诊。
     */
    @PostMapping("/{id}/end")
    public ApiResponse<ConsultationOrderVO> end(@PathVariable Long id,
                                                @Valid @RequestBody EndOrderRequest request,
                                                @AuthenticationPrincipal CurrentUser currentUser) {
        ConsultationOrder order = consultationOrderAppService.endOrder(
                currentUser, id, request.noPrescription(), request.version());
        return ApiResponse.ok(ConsultationOrderVO.from(order));
    }

    /**
     * 患者取消订单。
     */
    @PostMapping("/{id}/cancel")
    public ApiResponse<ConsultationOrderVO> cancel(@PathVariable Long id,
                                                   @Valid @RequestBody CancelOrderRequest request,
                                                   @AuthenticationPrincipal CurrentUser currentUser) {
        ConsultationOrder order = consultationOrderAppService.cancelOrder(
                currentUser, id, request.reason(), request.version());
        return ApiResponse.ok(ConsultationOrderVO.from(order));
    }

    /**
     * 管理员退款登记：把「待退款」订单置为「已退款」。
     */
    @PostMapping("/{id}/refund")
    public ApiResponse<ConsultationOrderVO> refund(@PathVariable Long id,
                                                   @Valid @RequestBody RefundOrderRequest request,
                                                   @AuthenticationPrincipal CurrentUser currentUser) {
        ConsultationOrder order = consultationOrderAppService.refundOrder(
                currentUser, id, request.version());
        return ApiResponse.ok(ConsultationOrderVO.from(order));
    }

    @GetMapping("/refunds")
    public ApiResponse<PageResponse<ConsultationOrderVO>> refunds(@AuthenticationPrincipal CurrentUser user,
            @RequestParam(defaultValue = "PENDING") RefundStatus status,
            @RequestParam(defaultValue = "") String keyword,
            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "10") int size) {
        var result = consultationOrderQueryService.refunds(user, status, keyword, page, size);
        return ApiResponse.ok(PageResponse.of(result.items().stream().map(ConsultationOrderVO::from).toList(),
                result.page(), result.size(), result.total()));
    }

    @GetMapping("/refunds/summary")
    public ApiResponse<RefundSummary> refundSummary(@AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(consultationOrderQueryService.refundSummary(user));
    }
}
