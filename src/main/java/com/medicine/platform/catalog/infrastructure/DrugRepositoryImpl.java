package com.medicine.platform.catalog.infrastructure;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import com.medicine.platform.catalog.domain.Drug;
import com.medicine.platform.catalog.domain.DrugRepository;

import org.springframework.stereotype.Repository;

/**
 * 药品仓储实现：委托 MyBatis Mapper 访问 MySQL。
 */
@Repository
public class DrugRepositoryImpl implements DrugRepository {

    private final DrugMapper drugMapper;

    public DrugRepositoryImpl(DrugMapper drugMapper) {
        this.drugMapper = drugMapper;
    }

    @Override
    public Optional<Drug> findById(Long id) {
        return Optional.ofNullable(drugMapper.findById(id));
    }

    @Override
    public List<Drug> findEnabledByIds(Collection<Long> ids) {
        return drugMapper.findEnabledByIds(ids);
    }

    @Override
    public Long insert(Drug drug) {
        drugMapper.insert(drug);
        return drug.getId();
    }

    @Override
    public boolean updateWithVersion(Drug drug, int expectedVersion) {
        return drugMapper.updateWithVersion(drug, expectedVersion) > 0;
    }
}
