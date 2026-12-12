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
     * 分页查询医生目录（含姓名、科室、医院、职称、问诊价、评分；仅 ACTIVE 医生）。
     *
     * @param departmentId 科室 ID；null 不限
     * @param keyword      姓名/擅长/科室/医院模糊搜索；null 不限
     * @param title        职称精确筛选；null 不限
     * @param online       在线状态；null 不限
     * @param hospitalLevel 医院等级；null 不限
     * @param sort         排序：comprehensive/ratingDesc/priceAsc/priceDesc
     * @param offset       偏移量，从 0 开始
     * @param limit        每页条数
     */
    List<Doctor> findDoctors(Long departmentId, String keyword, String title, Boolean online,
                             String hospitalLevel, String sort, int offset, int limit);

    /**
     * 统计满足目录筛选条件的医生总数。
     */
    long countDoctors(Long departmentId, String keyword, String title, Boolean online,
                      String hospitalLevel);
}
