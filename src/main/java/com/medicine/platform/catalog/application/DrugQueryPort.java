package com.medicine.platform.catalog.application;

import java.util.Optional;

import com.medicine.platform.catalog.domain.Drug;
import com.medicine.platform.catalog.domain.DrugStatus;
import com.medicine.platform.common.api.PageResponse;

/**
 * 药品目录查询端口（读模型），由 infrastructure 层用 MyBatis 实现。
 */
public interface DrugQueryPort {

    /**
     * 按关键字与状态分页查询药品，id 倒序。
     *
     * @param keyword 药品名称或编码模糊关键字，可为 {@code null}
     * @param status  药品状态，可为 {@code null} 表示不限制
     */
    PageResponse<Drug> listDrugs(String keyword, DrugStatus status, int page, int size);

    /**
     * 按编码查询药品，用于创建前校验编码唯一。
     */
    Optional<Drug> findByCode(String code);
}
