package com.medicine.platform.catalog.interfaces;

import java.util.Map;

import com.medicine.platform.catalog.application.DrugAppService;
import com.medicine.platform.catalog.application.DrugQueryService;
import com.medicine.platform.catalog.application.DrugSafetyAdminService;
import com.medicine.platform.catalog.application.DrugSafetyCommand;
import com.medicine.platform.catalog.domain.Drug;
import com.medicine.platform.catalog.interfaces.dto.ChangeDrugPriceRequest;
import com.medicine.platform.catalog.interfaces.dto.ChangeDrugStatusRequest;
import com.medicine.platform.catalog.interfaces.dto.CreateDrugRequest;
import com.medicine.platform.catalog.interfaces.dto.DrugVO;
import com.medicine.platform.catalog.interfaces.dto.UpdateDrugRequest;
import com.medicine.platform.catalog.interfaces.dto.UpdateDrugSafetyRequest;
import com.medicine.platform.common.api.ApiResponse;
import com.medicine.platform.common.api.PageResponse;
import com.medicine.platform.common.security.CurrentUser;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 药品目录接口。见《API 接口规范》§5.3。
 */
@RestController
@RequestMapping("/api/v1/drugs")
public class DrugController {

    private static final int MAX_SIZE = 100;

    private final DrugQueryService drugQueryService;
    private final DrugAppService drugAppService;
    private final DrugSafetyAdminService drugSafetyAdminService;

    public DrugController(DrugQueryService drugQueryService, DrugAppService drugAppService,
                          DrugSafetyAdminService drugSafetyAdminService) {
        this.drugQueryService = drugQueryService;
        this.drugAppService = drugAppService;
        this.drugSafetyAdminService = drugSafetyAdminService;
    }

    /**
     * 分页查询药品：医生、药师、管理员可查。
     */
    @GetMapping
    public ApiResponse<PageResponse<DrugVO>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal CurrentUser currentUser) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), MAX_SIZE);
        PageResponse<Drug> result = drugQueryService.listDrugs(currentUser, keyword, status,
                safePage, safeSize);
        return ApiResponse.ok(PageResponse.of(
                result.items().stream().map(DrugVO::from).toList(),
                result.page(), result.size(), result.total()));
    }

    /**
     * 新增药品：药师、管理员可操作，返回 201。
     */
    @PostMapping
    public ResponseEntity<ApiResponse<DrugVO>> create(@Valid @RequestBody CreateDrugRequest request,
                                                      @AuthenticationPrincipal CurrentUser currentUser) {
        Drug drug = drugAppService.createDrug(currentUser, request.code(), request.name(),
                request.specification(), request.unitPrice(), request.prescriptionRequired());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(DrugVO.from(drug)));
    }

    /**
     * 修改药品目录信息（名称/规格/处方药标记）。
     */
    @PutMapping("/{id}")
    public ApiResponse<DrugVO> update(@PathVariable Long id,
                                      @Valid @RequestBody UpdateDrugRequest request,
                                      @AuthenticationPrincipal CurrentUser currentUser) {
        Drug drug = drugAppService.updateCatalog(currentUser, id, request.name(),
                request.specification(), request.prescriptionRequired(), request.version());
        return ApiResponse.ok(DrugVO.from(drug));
    }

    /**
     * 启停药品。
     */
    @PatchMapping("/{id}/status")
    public ApiResponse<DrugVO> changeStatus(@PathVariable Long id,
                                            @Valid @RequestBody ChangeDrugStatusRequest request,
                                            @AuthenticationPrincipal CurrentUser currentUser) {
        Drug drug = drugAppService.changeStatus(currentUser, id, request.status(), request.version());
        return ApiResponse.ok(DrugVO.from(drug));
    }

    /**
     * 调整药品单价。
     */
    @PatchMapping("/{id}/price")
    public ApiResponse<DrugVO> changePrice(@PathVariable Long id,
                                           @Valid @RequestBody ChangeDrugPriceRequest request,
                                           @AuthenticationPrincipal CurrentUser currentUser) {
        Drug drug = drugAppService.changePrice(currentUser, id, request.unitPrice(), request.version());
        return ApiResponse.ok(DrugVO.from(drug));
    }

    /**
     * 读取药品安全参数（机器预审用）。
     */
    @GetMapping("/{id}/safety")
    public ApiResponse<Map<String, Object>> safety(@PathVariable Long id,
                                                   @AuthenticationPrincipal CurrentUser currentUser) {
        return ApiResponse.ok(drugSafetyAdminService.get(currentUser, id));
    }

    /**
     * 维护药品安全参数：单次含量、每日上限、疗程、成分标记、抗菌药分级。
     */
    @PatchMapping("/{id}/safety")
    public ApiResponse<Map<String, Object>> updateSafety(@PathVariable Long id,
                                                         @Valid @RequestBody UpdateDrugSafetyRequest request,
                                                         @AuthenticationPrincipal CurrentUser currentUser) {
        return ApiResponse.ok(drugSafetyAdminService.update(currentUser, id,
                new DrugSafetyCommand(request.version(), request.strength(), request.doseUnit(),
                        request.maxDailyDose(), request.maxDays(), request.allergen(),
                        request.antibioticLevel())));
    }
}
