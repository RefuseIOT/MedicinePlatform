package com.medicine.platform.catalog.domain;

import java.util.List;
import java.util.Optional;

/**
 * 医生档案仓储端口。
 */
public interface DoctorProfileRepository {

    Optional<DoctorProfile> findByUserId(Long userId);

    List<DoctorProfile> findByDepartmentId(Long departmentId);

    Long insert(DoctorProfile profile);

    boolean updateWithVersion(DoctorProfile profile, int expectedVersion);
}
