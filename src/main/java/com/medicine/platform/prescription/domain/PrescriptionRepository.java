package com.medicine.platform.prescription.domain;

import java.util.List;
import java.util.Optional;

/**
 * 处方聚合仓储端口。由 infrastructure 层用 MyBatis 实现。
 *
 * <p>读取必须同时加载处方主表与明细；写入必须在同一事务内完成主表条件更新与明细同步。
 * 归属条件进 SQL，医生/患者查询分别使用带 doctorId/patientId 的方法。</p>
 */
public interface PrescriptionRepository {

    Optional<Prescription> findAggregateById(Long id);

    Optional<Prescription> findAggregateByIdAndDoctorId(Long id, Long doctorId);

    Optional<Prescription> findAggregateByIdAndPatientId(Long id, Long patientId);

    /**
     * 插入处方与明细，返回数据库生成的主键。
     */
    Long insert(Prescription prescription);

    /**
     * 按 {@code id + status + version} 条件更新主表，并同步明细；返回是否更新成功。
     * 影响行数为 0 时由 application 层抛 40902。
     */
    boolean updateWithVersion(Prescription prescription, int expectedVersion);

    /**
     * 药师队列/过期扫描：按状态查询，按提交时间升序。
     */
    List<Prescription> findByStatus(PrescriptionStatus status, int limit);
}
