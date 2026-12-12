package com.medicine.platform.catalog.infrastructure;

import java.util.List;
import java.util.Optional;

import com.medicine.platform.catalog.domain.Doctor;
import com.medicine.platform.catalog.domain.DoctorDetail;
import com.medicine.platform.catalog.domain.DoctorProfile;
import com.medicine.platform.catalog.domain.DoctorProfileRepository;

import org.springframework.stereotype.Repository;

/**
 * 医生档案仓储实现：委托 MyBatis Mapper 访问 MySQL。
 */
@Repository
public class DoctorProfileRepositoryImpl implements DoctorProfileRepository {

    private final DoctorProfileMapper doctorProfileMapper;

    public DoctorProfileRepositoryImpl(DoctorProfileMapper doctorProfileMapper) {
        this.doctorProfileMapper = doctorProfileMapper;
    }

    @Override
    public Optional<DoctorProfile> findByUserId(Long userId) {
        return Optional.ofNullable(doctorProfileMapper.findByUserId(userId));
    }

    @Override
    public List<DoctorProfile> findByDepartmentId(Long departmentId) {
        return doctorProfileMapper.findByDepartmentId(departmentId);
    }

    @Override
    public Optional<DoctorDetail> findDoctorDetail(Long userId) {
        return Optional.ofNullable(doctorProfileMapper.findDoctorDetail(userId));
    }

    @Override
    public Long insert(DoctorProfile profile) {
        doctorProfileMapper.insert(profile);
        return profile.getUserId();
    }

    @Override
    public boolean updateWithVersion(DoctorProfile profile, int expectedVersion) {
        return doctorProfileMapper.updateWithVersion(profile, expectedVersion) > 0;
    }

    @Override
    public List<Doctor> findDoctors(Long departmentId, String keyword, String title, Boolean online,
                                    String hospitalLevel, String sort, int offset, int limit) {
        return doctorProfileMapper.findDoctors(departmentId, keyword, title, online,
                hospitalLevel, sort, offset, limit);
    }

    @Override
    public long countDoctors(Long departmentId, String keyword, String title, Boolean online,
                             String hospitalLevel) {
        return doctorProfileMapper.countDoctors(departmentId, keyword, title, online, hospitalLevel);
    }
}
