package com.medicine.platform.catalog.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.medicine.platform.catalog.domain.Doctor;
import com.medicine.platform.catalog.domain.DoctorProfile;

/**
 * 医生档案仓储实现的委托测试（mock Mapper，不起 Spring 上下文）。
 */
class DoctorProfileRepositoryImplTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 2, 10, 0);

    @Test
    void findDoctorsDelegatesToMapper() {
        DoctorProfileMapper mapper = mock(DoctorProfileMapper.class);
        Doctor doctor = new Doctor(2L, "李医生", 1L, "内科", "主任医师",
                "慢性咳嗽、哮喘", "河北省人民医院", "三甲", new BigDecimal("49.00"), true, null, 0);
        when(mapper.findDoctors(1L, null, null, null, null, "comprehensive", 0, 20)).thenReturn(List.of(doctor));

        DoctorProfileRepositoryImpl repository = new DoctorProfileRepositoryImpl(mapper);

        assertThat(repository.findDoctors(1L, null, null, null, null, "comprehensive", 0, 20)).containsExactly(doctor);
    }

    @Test
    void countDoctorsDelegatesToMapper() {
        DoctorProfileMapper mapper = mock(DoctorProfileMapper.class);
        when(mapper.countDoctors(null, null, null, null, null)).thenReturn(3L);

        DoctorProfileRepositoryImpl repository = new DoctorProfileRepositoryImpl(mapper);

        assertThat(repository.countDoctors(null, null, null, null, null)).isEqualTo(3L);
    }

    @Test
    void findByUserIdWrapsResultInOptional() {
        DoctorProfileMapper mapper = mock(DoctorProfileMapper.class);
        DoctorProfile profile = profile();
        when(mapper.findByUserId(2L)).thenReturn(profile);

        DoctorProfileRepositoryImpl repository = new DoctorProfileRepositoryImpl(mapper);

        assertThat(repository.findByUserId(2L)).containsSame(profile);
    }

    @Test
    void findByUserIdReturnsEmptyWhenAbsent() {
        DoctorProfileMapper mapper = mock(DoctorProfileMapper.class);
        when(mapper.findByUserId(99L)).thenReturn(null);

        DoctorProfileRepositoryImpl repository = new DoctorProfileRepositoryImpl(mapper);

        assertThat(repository.findByUserId(99L)).isEmpty();
    }

    @Test
    void findByDepartmentIdDelegatesToMapper() {
        DoctorProfileMapper mapper = mock(DoctorProfileMapper.class);
        DoctorProfile profile = profile();
        when(mapper.findByDepartmentId(1L)).thenReturn(List.of(profile));

        DoctorProfileRepositoryImpl repository = new DoctorProfileRepositoryImpl(mapper);

        assertThat(repository.findByDepartmentId(1L)).containsExactly(profile);
    }

    @Test
    void insertDelegatesAndReturnsUserId() {
        DoctorProfileMapper mapper = mock(DoctorProfileMapper.class);
        DoctorProfile profile = profile();

        DoctorProfileRepositoryImpl repository = new DoctorProfileRepositoryImpl(mapper);

        assertThat(repository.insert(profile)).isEqualTo(2L);
        verify(mapper).insert(profile);
    }

    @Test
    void updateWithVersionReturnsTrueWhenOneRowAffected() {
        DoctorProfileMapper mapper = mock(DoctorProfileMapper.class);
        DoctorProfile profile = profile();
        when(mapper.updateWithVersion(profile, 0)).thenReturn(1);

        DoctorProfileRepositoryImpl repository = new DoctorProfileRepositoryImpl(mapper);

        assertThat(repository.updateWithVersion(profile, 0)).isTrue();
    }

    @Test
    void updateWithVersionReturnsFalseWhenNoRowAffected() {
        DoctorProfileMapper mapper = mock(DoctorProfileMapper.class);
        DoctorProfile profile = profile();
        when(mapper.updateWithVersion(profile, 0)).thenReturn(0);

        DoctorProfileRepositoryImpl repository = new DoctorProfileRepositoryImpl(mapper);

        assertThat(repository.updateWithVersion(profile, 0)).isFalse();
    }

    private DoctorProfile profile() {
        return DoctorProfile.create(2L, 1L, "主任医师", "呼吸系统常见病",
                new BigDecimal("49.00"), "简介", true, NOW);
    }
}
