package com.medicine.platform.prescription.domain;

import java.time.LocalDateTime;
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
     * 按订单查最近一张处方：患者按 patient_id、医生按 doctor_id 过滤，归属条件进 SQL。
     * 用于「问诊结束后查看电子处方」与医生工作台展示本次处方。
     */
    Optional<Prescription> findAggregateByOrderIdAndPatientId(Long orderId, Long patientId);

    Optional<Prescription> findAggregateByOrderIdAndDoctorId(Long orderId, Long doctorId);

    /**
     * 插入处方与明细，返回数据库生成的主键。
     */
    Long insert(Prescription prescription);

    /**
     * 按 {@code id + expectedStatus + expectedVersion} 条件更新主表，并同步明细；
     * 返回是否更新成功。影响行数为 0 时由 application 层抛 40902。
     *
     * <p>{@code expectedStatus} 必须是<b>调用领域迁移方法前</b>的状态。领域方法会把
     * 聚合内的 {@code status} 改成目标状态，因此仓储不能用 {@code prescription.getStatus()}
     * 去匹配旧行；application 需要先保存旧状态，或直接使用返回流转记录的
     * {@link PrescriptionFlowRecord#fromStatus()}。</p>
     */
    boolean updateWithVersion(Prescription prescription, PrescriptionStatus expectedStatus,
                              int expectedVersion);

    /**
     * 药师队列/管理查询：按状态查询，按提交时间升序。
     *
     * @param limit  最多返回条数，必须大于 0
     * @param offset 跳过条数，必须大于等于 0
     */
    List<Prescription> findByStatus(PrescriptionStatus status, int limit, int offset);

    /**
     * 医生本人的处方分页查询：归属条件 {@code doctor_id} 必须进 SQL。
     *
     * @param status      可选的处方状态
     * @param patientName 可选的 patientName 模糊匹配（患者姓名）
     * @param orderId     可选的订单 ID
     */
    List<Prescription> findByDoctorId(Long doctorId, PrescriptionStatus status, String patientName,
                                      Long orderId, int limit, int offset);

    /**
     * 与 {@link #findByDoctorId} 相同筛选条件下的总条数。
     */
    long countByDoctorId(Long doctorId, PrescriptionStatus status, String patientName, Long orderId);

    /**
     * 过期扫描：查询 {@code PENDING_DISPENSING} 且 {@code valid_until < before} 的处方，
     * 按 {@code valid_until} 升序。把时间条件下推到 SQL，避免先取一批再内存过滤导致漏单。
     */
    List<Prescription> findExpired(LocalDateTime before, int limit);
}
