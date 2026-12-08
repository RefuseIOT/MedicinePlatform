package com.medicine.platform.prescription.interfaces;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.medicine.platform.common.api.ApiResponse;
import com.medicine.platform.common.api.PageResponse;
import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.prescription.application.PrescriptionQueryService;
import com.medicine.platform.prescription.domain.Prescription;
import com.medicine.platform.prescription.interfaces.dto.PrescriptionVO;

/**
 * 药师审方队列接口。
 */
@RestController
@RequestMapping("/api/v1/pharmacy/prescriptions")
public class PharmacyPrescriptionController {

    private final PrescriptionQueryService prescriptionQueryService;

    public PharmacyPrescriptionController(PrescriptionQueryService prescriptionQueryService) {
        this.prescriptionQueryService = prescriptionQueryService;
    }

    /**
     * 分页查询药师审方队列，按提交时间升序。
     */
    @GetMapping
    public ApiResponse<PageResponse<PrescriptionVO>> list(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal CurrentUser currentUser) {
        PageResponse<Prescription> result = prescriptionQueryService.listReviewQueue(
                currentUser, status, page, size);
        List<PrescriptionVO> items = result.items().stream()
                .map(PrescriptionVO::from)
                .toList();
        return ApiResponse.ok(PageResponse.of(items, result.page(), result.size(), result.total()));
    }
}
