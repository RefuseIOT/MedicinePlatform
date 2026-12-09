package com.medicine.platform.catalog.domain;

import java.util.List;
import java.util.Optional;

/**
 * 医生档案仓储端口。
 */
public interface DoctorProfileRepository {

    Optional<DoctorProfile> findByUserId(Long userId);

    /**
     * 医生详情：联表 sys_user/department，含姓名、简介与在线状态；只返回 ACTIVE 医生。
     */
    Optional<DoctorDetail> findDoctorDetail(Long userId);

    List<DoctorProfile> findByDepartmentId(Long departmentId);

    Long insert(DoctorProfile profile);

    boolean updateWithVersion(DoctorProfile profile, int expectedVersion);

    /**
     * 分页查询医生目录（含姓名、科室名、问诊价等浏览字段）。
     *
     * @param departmentId 科室 ID；为 null 时查询全部
     * @param offset       偏移量，从 0 开始
     * @param limit        每页条数
     * @return 医生目录列表（只读查询模型）
     */
    List<Doctor> findDoctors(Long departmentId, int offset, int limit);

    /**
     * 统计医生总数。
     *
     * @param departmentId 科室 ID；为 null 时统计全部
     * @return 医生总数
     */
    long countDoctors(Long departmentId);
}
