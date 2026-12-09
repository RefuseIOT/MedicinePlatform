package com.medicine.platform.catalog.application;

import java.util.List;
import java.util.Map;

import com.medicine.platform.catalog.domain.Department;
import com.medicine.platform.catalog.domain.DepartmentRepository;
import com.medicine.platform.catalog.domain.Doctor;
import com.medicine.platform.catalog.domain.DoctorProfileRepository;
import com.medicine.platform.common.api.PageQuery;
import com.medicine.platform.common.api.PageResponse;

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
        PageQuery paging = PageQuery.of(page, size);
        long total = doctorProfileRepository.countDoctors(departmentId);
        List<Doctor> raw = doctorProfileRepository.findDoctors(departmentId,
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
}
