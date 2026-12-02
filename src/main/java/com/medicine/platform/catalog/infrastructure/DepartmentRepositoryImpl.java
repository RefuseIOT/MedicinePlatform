package com.medicine.platform.catalog.infrastructure;

import java.util.List;

import com.medicine.platform.catalog.domain.Department;
import com.medicine.platform.catalog.domain.DepartmentRepository;

import org.springframework.stereotype.Repository;

/**
 * 科室仓储实现：委托 MyBatis Mapper 查询 MySQL。
 */
@Repository
public class DepartmentRepositoryImpl implements DepartmentRepository {

    private final DepartmentMapper departmentMapper;

    public DepartmentRepositoryImpl(DepartmentMapper departmentMapper) {
        this.departmentMapper = departmentMapper;
    }

    @Override
    public List<Department> findAllEnabled() {
        return departmentMapper.findAllEnabled();
    }
}
