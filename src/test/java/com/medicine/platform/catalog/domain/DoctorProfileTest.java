package com.medicine.platform.catalog.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

import com.medicine.platform.common.exception.BizException;

/**
 * 医生档案的字段与版本测试。
 */
class DoctorProfileTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 2, 10, 0);

    @Test
    void createRejectsNegativeConsultationFee() {
        BizException exception = catchThrowableOfType(() -> DoctorProfile.create(2L, 1L, "主任医师",
                "呼吸系统常见病", new BigDecimal("-1.00"), null, true, NOW), BizException.class);
        assertThat(exception.getCode()).isEqualTo(40002);
    }

    @Test
    void updateProfileIncrementsVersion() {
        DoctorProfile profile = profile();

        profile.updateProfile(2L, "副主任医师", "普外科常见病", new BigDecimal("59.00"),
                "简介", 0, NOW.plusMinutes(1));

        assertThat(profile.getDepartmentId()).isEqualTo(2L);
        assertThat(profile.getTitle()).isEqualTo("副主任医师");
        assertThat(profile.getConsultationFee()).isEqualByComparingTo("59.00");
        assertThat(profile.getVersion()).isEqualTo(1);
    }

    @Test
    void updateProfileWithInvalidFeeDoesNotMutateAggregate() {
        DoctorProfile profile = profile();

        BizException exception = catchThrowableOfType(
                () -> profile.updateProfile(2L, "副主任医师", "普外科常见病",
                        new BigDecimal("-1.00"), "简介", 0, NOW.plusMinutes(1)),
                BizException.class);

        assertThat(exception.getCode()).isEqualTo(40002);
        assertThat(profile.getDepartmentId()).isEqualTo(1L);
        assertThat(profile.getTitle()).isEqualTo("主任医师");
        assertThat(profile.getConsultationFee()).isEqualByComparingTo("49.00");
        assertThat(profile.getVersion()).isZero();
        assertThat(profile.getUpdatedAt()).isEqualTo(NOW);
    }

    @Test
    void updateProfileWithBlankTitleDoesNotMutateAggregate() {
        DoctorProfile profile = profile();

        BizException exception = catchThrowableOfType(
                () -> profile.updateProfile(2L, " ", "普外科常见病",
                        new BigDecimal("59.00"), "简介", 0, NOW.plusMinutes(1)),
                BizException.class);

        assertThat(exception.getCode()).isEqualTo(40002);
        assertThat(profile.getDepartmentId()).isEqualTo(1L);
        assertThat(profile.getTitle()).isEqualTo("主任医师");
        assertThat(profile.getVersion()).isZero();
    }

    @Test
    void changeOnlineStatusIncrementsVersion() {
        DoctorProfile profile = profile();
        profile.changeOnlineStatus(false, 0, NOW.plusMinutes(1));
        assertThat(profile.isOnline()).isFalse();
        assertThat(profile.getVersion()).isEqualTo(1);
    }

    private DoctorProfile profile() {
        return DoctorProfile.create(2L, 1L, "主任医师", "呼吸系统常见病",
                new BigDecimal("49.00"), "简介", true, NOW);
    }
}
