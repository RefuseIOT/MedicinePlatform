package com.medicine.platform.catalog.application;

import java.util.List;
import java.util.Map;

import com.medicine.platform.catalog.domain.Department;
import com.medicine.platform.catalog.domain.DepartmentRepository;
import com.medicine.platform.catalog.domain.Doctor;
import com.medicine.platform.catalog.domain.DoctorDetail;
import com.medicine.platform.catalog.domain.DoctorProfileRepository;
import com.medicine.platform.common.api.ErrorCode;
import com.medicine.platform.common.api.PageQuery;
import com.medicine.platform.common.api.PageResponse;
import com.medicine.platform.common.exception.BizException;

import org.springframework.stereotype.Service;

/**
 * 基础数据查询应用服务。委托 catalog 的仓储端口读取真实数据，不再持有内存种子。
 */
@Service
public class CatalogQueryService {

    private final DepartmentRepository departmentRepository;
    private final DoctorProfileRepository doctorProfileRepository;
    private final DoctorRatingPort doctorRatingPort;

    public CatalogQueryService(DepartmentRepository departmentRepository,
                               DoctorProfileRepository doctorProfileRepository,
                               DoctorRatingPort doctorRatingPort) {
        this.departmentRepository = departmentRepository;
        this.doctorProfileRepository = doctorProfileRepository;
        this.doctorRatingPort = doctorRatingPort;
    }

    public List<Department> listDepartments() {
        return departmentRepository.findAllEnabled();
    }

    public PageResponse<Doctor> listDoctors(Long departmentId, int page, int size) {
        return listDoctors(departmentId, null, null, null, null, "comprehensive", page, size);
    }

    /**
     * 医生目录搜索/筛选/排序。关键字、职称、在线状态、医院等级都下推到 SQL，
     * 避免前端只过滤当前页造成“翻页后搜不到”的假象。
     */
    public PageResponse<Doctor> listDoctors(Long departmentId, String keyword, String title,
                                            Boolean online, String hospitalLevel, String sort,
                                            int page, int size) {
        PageQuery paging = PageQuery.of(page, size);
        String normalizedKeyword = normalize(keyword);
        String normalizedTitle = normalize(title);
        String normalizedHospitalLevel = normalize(hospitalLevel);
        String normalizedSort = normalizeSort(sort);
        long total = doctorProfileRepository.countDoctors(departmentId, normalizedKeyword,
                normalizedTitle, online, normalizedHospitalLevel);
        List<Doctor> raw = doctorProfileRepository.findDoctors(departmentId, normalizedKeyword,
                normalizedTitle, online, normalizedHospitalLevel, normalizedSort,
                (int) paging.offset(), paging.size());
        Map<Long, DoctorRatingPort.DoctorRating> ratings = doctorRatingPort.summarize(
                raw.stream().map(Doctor::id).toList());
        List<Doctor> items = raw.stream()
                .map(doctor -> {
                    DoctorRatingPort.DoctorRating rating = ratings.getOrDefault(
                            doctor.id(), DoctorRatingPort.DoctorRating.empty());
                    return doctor.withRating(rating.average(), rating.count());
                })
                .toList();
        return PageResponse.of(items, paging.page(), paging.size(), paging.total(total));
    }

    private String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String normalizeSort(String sort) {
        return switch (sort == null ? "" : sort.trim()) {
            case "ratingDesc" -> "ratingDesc";
            case "priceAsc" -> "priceAsc";
            case "priceDesc" -> "priceDesc";
            default -> "comprehensive";
        };
    }

    /**
     * 医生详情：仅返回 ACTIVE 医生；评分由 review 端口补齐，供详情页和评价区使用。
     */
    public DoctorDetail getDoctorDetail(Long doctorId) {
        DoctorDetail detail = doctorProfileRepository.findDoctorDetail(doctorId)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND.getCode(), "医生不存在或已停用"));
        DoctorRatingPort.DoctorRating rating = doctorRatingPort
                .summarize(List.of(doctorId))
                .getOrDefault(doctorId, DoctorRatingPort.DoctorRating.empty());
        return detail.withRating(rating.average(), rating.count());
    }
}
