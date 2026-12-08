package com.medicine.platform.catalog.infrastructure;

import java.util.List;
import java.util.Optional;

import com.medicine.platform.catalog.application.DrugQueryPort;
import com.medicine.platform.catalog.domain.Drug;
import com.medicine.platform.catalog.domain.DrugStatus;
import com.medicine.platform.common.api.PageResponse;

import org.springframework.stereotype.Repository;

/**
 * 药品目录查询端口实现：委托 MyBatis Mapper 读取 MySQL。
 */
@Repository
public class DrugQueryPortImpl implements DrugQueryPort {

    private final DrugMapper drugMapper;

    public DrugQueryPortImpl(DrugMapper drugMapper) {
        this.drugMapper = drugMapper;
    }

    @Override
    public PageResponse<Drug> listDrugs(String keyword, DrugStatus status, int page, int size) {
        long total = drugMapper.countDrugs(keyword, status);
        int offset = (page - 1) * size;
        List<Drug> items = drugMapper.listDrugs(keyword, status, offset, size);
        return PageResponse.of(items, page, size, (int) total);
    }

    @Override
    public Optional<Drug> findByCode(String code) {
        return Optional.ofNullable(drugMapper.findByCode(code));
    }
}
