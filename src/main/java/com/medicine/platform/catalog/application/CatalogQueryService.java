package com.medicine.platform.catalog.application;

import java.util.List;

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

    public CatalogQueryService(DepartmentRepository departmentRepository,
                               DoctorProfileRepository doctorProfileRepository) {
        this.departmentRepository = departmentRepository;
        this.doctorProfileRepository = doctorProfileRepository;
    }

    public List<Department> listDepartments() {
        return departmentRepository.findAllEnabled();
    }

    public PageResponse<Doctor> listDoctors(Long departmentId, int page, int size) {
        PageQuery paging = PageQuery.of(page, size);
        long total = doctorProfileRepository.countDoctors(departmentId);
        List<Doctor> items = doctorProfileRepository.findDoctors(departmentId,
                (int) paging.offset(), paging.size());
        return PageResponse.of(items, paging.page(), paging.size(), paging.total(total));
    }
}
