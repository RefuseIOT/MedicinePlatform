package com.medicine.platform.catalog.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import com.medicine.platform.common.api.ErrorCode;
import com.medicine.platform.common.domain.DomainAssert;
import com.medicine.platform.common.exception.BizException;

import lombok.Getter;

/**
 * 医生档案实体，与 {@code sys_user} 共享主键（{@code user_id}）。
 *
 * <p>只保存医生专属属性：科室、职称、擅长、问诊价、简介、在线状态。
 * 姓名/手机号/账号状态在 identity 模块的 {@code User} 中。</p>
 */
@Getter
public class DoctorProfile {

    private Long userId;
    private Long departmentId;
    private String title;
    private String specialty;
    private BigDecimal consultationFee;
    private String introduction;
    private boolean online;
    private int version;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    private DoctorProfile() {
    }

    public static DoctorProfile create(Long userId, Long departmentId, String title, String specialty,
                                       BigDecimal consultationFee, String introduction, boolean online,
                                       LocalDateTime now) {
        DomainAssert.positive(userId, "医生用户");
        DomainAssert.positive(departmentId, "科室");
        Objects.requireNonNull(now, "now");

        DoctorProfile profile = new DoctorProfile();
        profile.userId = userId;
        profile.departmentId = departmentId;
        profile.title = DomainAssert.text(title, "职称", 1, 50);
        profile.specialty = DomainAssert.text(specialty, "擅长", 1, 500);
        profile.consultationFee = DomainAssert.money(consultationFee, "问诊价");
        profile.introduction = DomainAssert.optionalText(introduction, "简介", 1000);
        profile.online = online;
        profile.version = 0;
        profile.createdAt = now;
        profile.updatedAt = now;
        return profile;
    }

    public static DoctorProfile reconstitute(Long userId, Long departmentId, String title,
                                             String specialty, BigDecimal consultationFee,
                                             String introduction, boolean online, int version,
                                             LocalDateTime createdAt, LocalDateTime updatedAt) {
        DoctorProfile profile = new DoctorProfile();
        profile.userId = userId;
        profile.departmentId = departmentId;
        profile.title = title;
        profile.specialty = specialty;
        profile.consultationFee = consultationFee;
        profile.introduction = introduction;
        profile.online = online;
        profile.version = version;
        profile.createdAt = createdAt;
        profile.updatedAt = updatedAt;
        return profile;
    }

    public void updateProfile(Long departmentId, String title, String specialty,
                              BigDecimal consultationFee, String introduction,
                              int expectedVersion, LocalDateTime now) {
        Objects.requireNonNull(now, "now");
        DomainAssert.positive(departmentId, "科室");
        assertVersion(expectedVersion);
        // 全部校验通过后再赋值，避免部分字段已更新、version 未变。
        String normalizedTitle = DomainAssert.text(title, "职称", 1, 50);
        String normalizedSpecialty = DomainAssert.text(specialty, "擅长", 1, 500);
        BigDecimal normalizedFee = DomainAssert.money(consultationFee, "问诊价");
        String normalizedIntroduction = DomainAssert.optionalText(introduction, "简介", 1000);

        this.departmentId = departmentId;
        this.title = normalizedTitle;
        this.specialty = normalizedSpecialty;
        this.consultationFee = normalizedFee;
        this.introduction = normalizedIntroduction;
        touch(now);
    }

    public void changeOnlineStatus(boolean online, int expectedVersion, LocalDateTime now) {
        Objects.requireNonNull(now, "now");
        assertVersion(expectedVersion);
        this.online = online;
        touch(now);
    }

    private void touch(LocalDateTime now) {
        this.updatedAt = Objects.requireNonNull(now, "now");
        this.version++;
    }

    private void assertVersion(int expectedVersion) {
        if (version != expectedVersion) {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("currentVersion", version);
            data.put("expectedVersion", expectedVersion);
            throw new BizException(ErrorCode.VERSION_CONFLICT.getCode(),
                    "医生档案已被修改，请刷新后重试", data);
        }
    }
}
