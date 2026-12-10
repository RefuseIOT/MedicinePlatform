package com.medicine.platform.catalog.interfaces;

import com.medicine.platform.catalog.application.CatalogQueryService;
import com.medicine.platform.catalog.domain.Doctor;
import com.medicine.platform.catalog.domain.DoctorDetail;
import com.medicine.platform.common.api.ApiResponse;
import com.medicine.platform.common.api.PageQuery;
import com.medicine.platform.common.api.PageResponse;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 医生目录查询接口。见《API 接口规范》§5.2。
 */
@RestController
@RequestMapping("/api/v1/doctors")
public class DoctorController {

    private final CatalogQueryService catalogQueryService;

    public DoctorController(CatalogQueryService catalogQueryService) {
        this.catalogQueryService = catalogQueryService;
    }

    @GetMapping
    public ApiResponse<PageResponse<Doctor>> list(
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String title,
            @RequestParam(required = false) Boolean online,
            @RequestParam(required = false) String hospitalLevel,
            @RequestParam(defaultValue = "comprehensive") String sort,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        PageQuery paging = PageQuery.of(page, size);
        return ApiResponse.ok(catalogQueryService.listDoctors(departmentId, keyword, title, online,
                hospitalLevel, sort, paging.page(), paging.size()));
    }

    /**
     * 医生详情：姓名、科室、职称、擅长、简介、问诊价、在线状态与评分汇总。
     */
    @GetMapping("/{doctorId}")
    public ApiResponse<DoctorDetail> detail(@PathVariable Long doctorId) {
        return ApiResponse.ok(catalogQueryService.getDoctorDetail(doctorId));
    }
}
