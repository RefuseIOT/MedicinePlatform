package com.medicine.platform.catalog.domain;

import java.util.List;

/**
 * 科室查询仓储端口。只读，不提供增删改。
 */
public interface DepartmentRepository {

    /**
     * 查询所有启用科室，按排序号升序。
     *
     * @return 启用科室列表，无数据返回空列表
     */
    List<Department> findAllEnabled();
}
