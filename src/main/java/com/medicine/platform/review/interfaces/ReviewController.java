package com.medicine.platform.review.interfaces;

import java.util.List;

import com.medicine.platform.common.api.ApiResponse;
import com.medicine.platform.common.api.PageQuery;
import com.medicine.platform.common.api.PageResponse;
import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.review.application.ReviewAppService;
import com.medicine.platform.review.domain.DoctorReview;
import com.medicine.platform.review.domain.RatingSummary;
import com.medicine.platform.review.interfaces.dto.CreateReviewRequest;
import com.medicine.platform.review.interfaces.dto.DoctorRatingVO;
import com.medicine.platform.review.interfaces.dto.DoctorReviewVO;
import com.medicine.platform.review.interfaces.dto.UpdateReviewStatusRequest;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 医生评价接口：患者提交/查看、医生公开评价、管理员审核。
 */
@RestController
@RequestMapping("/api/v1")
public class ReviewController {

    private final ReviewAppService reviewAppService;

    public ReviewController(ReviewAppService reviewAppService) {
        this.reviewAppService = reviewAppService;
    }

    /**
     * 患者提交评价：仅已完成订单、仅订单患者、一单一评。
     */
    @PostMapping("/consultation-orders/{orderId}/review")
    public ResponseEntity<ApiResponse<DoctorReviewVO>> submit(
            @PathVariable Long orderId,
            @Valid @RequestBody CreateReviewRequest request,
            @AuthenticationPrincipal CurrentUser currentUser) {
        DoctorReview review = reviewAppService.submit(currentUser, orderId, request.rating(),
                request.dimensions(), request.tags(), request.comment(),
                Boolean.TRUE.equals(request.anonymous()));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(DoctorReviewVO.from(review)));
    }

    /**
     * 按订单查看评价：患者本人、订单医生、管理员。
     */
    @GetMapping("/consultation-orders/{orderId}/review")
    public ApiResponse<DoctorReviewVO> byOrder(@PathVariable Long orderId,
                                               @AuthenticationPrincipal CurrentUser currentUser) {
        return ApiResponse.ok(DoctorReviewVO.from(
                reviewAppService.getByOrder(currentUser, orderId)));
    }

    /**
     * 医生公开评价列表（只返回 VISIBLE）。
     */
    @GetMapping("/doctors/{doctorId}/reviews")
    public ApiResponse<PageResponse<DoctorReviewVO>> listByDoctor(
            @PathVariable Long doctorId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        PageQuery paging = PageQuery.of(page, size);
        PageResponse<DoctorReview> result = reviewAppService.listByDoctor(
                doctorId, paging.page(), paging.size());
        List<DoctorReviewVO> items = result.items().stream().map(DoctorReviewVO::from).toList();
        return ApiResponse.ok(PageResponse.of(items, result.page(), result.size(), result.total()));
    }

    /**
     * 医生评分汇总（平均分/评价数）。
     */
    @GetMapping("/doctors/{doctorId}/rating")
    public ApiResponse<DoctorRatingVO> rating(@PathVariable Long doctorId) {
        RatingSummary summary = reviewAppService.summary(doctorId);
        return ApiResponse.ok(DoctorRatingVO.from(doctorId, summary));
    }

    /**
     * 管理员隐藏/恢复评价。
     */
    @PatchMapping("/admin/reviews/{id}/status")
    public ApiResponse<DoctorReviewVO> moderate(@PathVariable Long id,
                                                @Valid @RequestBody UpdateReviewStatusRequest request,
                                                @AuthenticationPrincipal CurrentUser currentUser) {
        return ApiResponse.ok(DoctorReviewVO.from(
                reviewAppService.moderate(currentUser, id, request.status())));
    }
}
