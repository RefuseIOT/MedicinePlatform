package com.medicine.platform.prescription.interfaces;

import java.util.List;

import jakarta.validation.Valid;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.medicine.platform.common.api.ApiResponse;
import com.medicine.platform.common.api.PageResponse;
import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.common.security.Role;
import com.medicine.platform.prescription.application.PrescriptionAppService;
import com.medicine.platform.prescription.application.PrescriptionItemCommand;
import com.medicine.platform.prescription.application.PrescriptionQueryService;
import com.medicine.platform.prescription.application.PrescriptionRiskService;
import com.medicine.platform.prescription.domain.Prescription;
import com.medicine.platform.prescription.domain.PrescriptionRisk;
import com.medicine.platform.prescription.interfaces.dto.ApprovePrescriptionRequest;
import com.medicine.platform.prescription.interfaces.dto.CancelPrescriptionRequest;
import com.medicine.platform.prescription.interfaces.dto.CreatePrescriptionRequest;
import com.medicine.platform.prescription.interfaces.dto.DispensePrescriptionRequest;
import com.medicine.platform.prescription.interfaces.dto.PrescriptionFlowRecordVO;
import com.medicine.platform.prescription.interfaces.dto.PrescriptionItemRequest;
import com.medicine.platform.prescription.interfaces.dto.PrescriptionVO;
import com.medicine.platform.prescription.interfaces.dto.RejectPrescriptionRequest;
import com.medicine.platform.prescription.interfaces.dto.SubmitPrescriptionRequest;
import com.medicine.platform.prescription.interfaces.dto.UpdatePrescriptionRequest;

/**
 * 处方接口：草稿创建/编辑/详情/提交审核。
 */
@RestController
@RequestMapping("/api/v1")
public class PrescriptionController {

    private final PrescriptionAppService prescriptionAppService;
    private final PrescriptionQueryService prescriptionQueryService;
    private final PrescriptionRiskService prescriptionRiskService;

    public PrescriptionController(PrescriptionAppService prescriptionAppService,
                                  PrescriptionQueryService prescriptionQueryService,
                                  PrescriptionRiskService prescriptionRiskService) {
        this.prescriptionAppService = prescriptionAppService;
        this.prescriptionQueryService = prescriptionQueryService;
        this.prescriptionRiskService = prescriptionRiskService;
    }

    /**
     * 创建处方草稿。
     */
    @PostMapping("/consultation-orders/{orderId}/prescriptions")
    public ApiResponse<PrescriptionVO> create(@PathVariable Long orderId,
                                              @Valid @RequestBody CreatePrescriptionRequest request,
                                              @AuthenticationPrincipal CurrentUser currentUser) {
        Prescription prescription = prescriptionAppService.createDraft(currentUser, orderId,
                request.diagnosis(), toCommands(request.items()));
        return ApiResponse.ok(PrescriptionVO.from(prescription));
    }

    /**
     * 修改处方草稿。
     */
    @PutMapping("/prescriptions/{id}")
    public ApiResponse<PrescriptionVO> update(@PathVariable Long id,
                                              @Valid @RequestBody UpdatePrescriptionRequest request,
                                              @AuthenticationPrincipal CurrentUser currentUser) {
        Prescription prescription = prescriptionAppService.updateDraft(currentUser, id,
                request.diagnosis(), toCommands(request.items()), request.version());
        return ApiResponse.ok(PrescriptionVO.from(prescription));
    }

    /**
     * 医生本人的处方列表：按患者姓名 / 状态 / 订单筛选，更新时间倒序。
     *
     * <p>替代「只能输入处方 ID 查询」的旧交互，让医生保存草稿后可以直接从列表继续。</p>
     */
    @GetMapping("/prescriptions")
    public ApiResponse<PageResponse<PrescriptionVO>> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String patientName,
            @RequestParam(required = false) Long orderId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal CurrentUser currentUser) {
        PageResponse<Prescription> result = prescriptionQueryService.listMine(currentUser, status,
                patientName, orderId, page, size);
        List<PrescriptionVO> items = result.items().stream().map(PrescriptionVO::from).toList();
        return ApiResponse.ok(PageResponse.of(items, result.page(), result.size(), result.total()));
    }

    /**
     * 查询处方详情。
     */
    @GetMapping("/prescriptions/{id}")
    public ApiResponse<PrescriptionVO> detail(@PathVariable Long id,
                                              @AuthenticationPrincipal CurrentUser currentUser) {
        return ApiResponse.ok(PrescriptionVO.from(
                prescriptionQueryService.getPrescription(currentUser, id),
                currentUser.role() == Role.PHARMACIST));
    }

    /**
     * 提交处方审核。
     */
    @PostMapping("/prescriptions/{id}/submit")
    public ApiResponse<PrescriptionVO> submit(@PathVariable Long id,
                                              @Valid @RequestBody SubmitPrescriptionRequest request,
                                              @AuthenticationPrincipal CurrentUser currentUser) {
        Prescription prescription = prescriptionAppService.submit(currentUser, id, request.version());
        return ApiResponse.ok(PrescriptionVO.from(prescription));
    }

    /**
     * 撤回已提交的处方（T2，药师处理前开方医生可撤回）。
     */
    @PostMapping("/prescriptions/{id}/withdraw")
    public ApiResponse<PrescriptionVO> withdraw(@PathVariable Long id,
                                                @Valid @RequestBody SubmitPrescriptionRequest request,
                                                @AuthenticationPrincipal CurrentUser currentUser) {
        Prescription prescription = prescriptionAppService.withdraw(currentUser, id, request.version());
        return ApiResponse.ok(PrescriptionVO.from(prescription));
    }

    /**
     * 作废处方：草稿走 T7，已驳回走 T6，需填理由。
     */
    @PostMapping("/prescriptions/{id}/cancel")
    public ApiResponse<PrescriptionVO> cancel(@PathVariable Long id,
                                              @Valid @RequestBody CancelPrescriptionRequest request,
                                              @AuthenticationPrincipal CurrentUser currentUser) {
        Prescription prescription = prescriptionAppService.cancel(currentUser, id, request.version(),
                request.reason());
        return ApiResponse.ok(PrescriptionVO.from(prescription));
    }

    /**
     * 药师审核通过。
     */
    @PostMapping("/prescriptions/{id}/approve")
    public ApiResponse<PrescriptionVO> approve(@PathVariable Long id,
                                               @Valid @RequestBody ApprovePrescriptionRequest request,
                                               @AuthenticationPrincipal CurrentUser currentUser) {
        Prescription prescription = prescriptionAppService.approve(currentUser, id, request.version(),
                request.comment());
        return ApiResponse.ok(PrescriptionVO.from(prescription));
    }

    /**
     * 机器预审：返回该处方的全部风险项（供审方页展示，与审核时的拦截规则同源）。
     */
    @GetMapping("/prescriptions/{id}/risks")
    public ApiResponse<List<PrescriptionRisk>> risks(@PathVariable Long id,
                                                     @AuthenticationPrincipal CurrentUser currentUser) {
        Prescription prescription = prescriptionQueryService.getPrescription(currentUser, id);
        return ApiResponse.ok(prescriptionRiskService.analyze(prescription));
    }

    /**
     * 药师审核驳回。
     */
    @PostMapping("/prescriptions/{id}/reject")
    public ApiResponse<PrescriptionVO> reject(@PathVariable Long id,
                                              @Valid @RequestBody RejectPrescriptionRequest request,
                                              @AuthenticationPrincipal CurrentUser currentUser) {
        Prescription prescription = prescriptionAppService.reject(currentUser, id, request.version(),
                request.reason());
        return ApiResponse.ok(PrescriptionVO.from(prescription));
    }

    /**
     * 药师核销。
     */
    @PostMapping("/prescriptions/{id}/dispense")
    public ApiResponse<PrescriptionVO> dispense(@PathVariable Long id,
                                                @Valid @RequestBody DispensePrescriptionRequest request,
                                                @AuthenticationPrincipal CurrentUser currentUser) {
        Prescription prescription = prescriptionAppService.dispense(currentUser, id, request.version(),
                request.voucherNo());
        return ApiResponse.ok(PrescriptionVO.from(prescription));
    }

    /**
     * 按订单查询最近一张处方（患者/医生用，用于电子处方与工作台展示）。
     */
    @GetMapping("/consultation-orders/{orderId}/prescriptions")
    public ApiResponse<PrescriptionVO> byOrder(@PathVariable Long orderId,
                                               @AuthenticationPrincipal CurrentUser currentUser) {
        return ApiResponse.ok(PrescriptionVO.from(
                prescriptionQueryService.getByOrderId(currentUser, orderId)));
    }

    /**
     * 查询处方流转时间线。
     */
    @GetMapping("/prescriptions/{id}/timeline")
    public ApiResponse<List<PrescriptionFlowRecordVO>> timeline(
            @PathVariable Long id, @AuthenticationPrincipal CurrentUser currentUser) {
        return ApiResponse.ok(prescriptionQueryService.getTimeline(currentUser, id).stream()
                .map(PrescriptionFlowRecordVO::from)
                .toList());
    }

    private List<PrescriptionItemCommand> toCommands(List<PrescriptionItemRequest> items) {
        return items.stream()
                .map(item -> new PrescriptionItemCommand(item.drugId(), item.quantity(),
                        item.dosage(), item.days(), item.singleDose(), item.doseUnit(),
                        item.frequencyPerDay()))
                .toList();
    }
}
