package com.medicine.platform.catalog.infrastructure;

import java.util.List;

import com.medicine.platform.catalog.domain.Department;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

/**
 * department 的 MyBatis Mapper。列名 snake_case 与字段 camelCase 由 mybatis 配置自动映射。
 */
@Mapper
public interface DepartmentMapper {

    @Select("SELECT id, name, sort_no AS sort FROM department WHERE status = 'ENABLED' ORDER BY sort_no, id")
    List<Department> findAllEnabled();
}
