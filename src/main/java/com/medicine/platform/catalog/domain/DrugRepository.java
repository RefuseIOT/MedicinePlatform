package com.medicine.platform.catalog.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * 药品仓储端口。开方时用 {@code findEnabledByIds} 批量校验药品状态，避免 N+1。
 */
public interface DrugRepository {

    Optional<Drug> findById(Long id);

    List<Drug> findEnabledByIds(Collection<Long> ids);

    Long insert(Drug drug);

    boolean updateWithVersion(Drug drug, int expectedVersion);
}
