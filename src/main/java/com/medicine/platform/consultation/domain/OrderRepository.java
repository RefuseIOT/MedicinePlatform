package com.medicine.platform.consultation.domain;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 问诊订单仓储端口。由 infrastructure 层用 MyBatis 实现。
 *
 * <p>归属条件必须进 SQL：患者/医生查询分别使用 {@code findByIdAndPatientId} /
 * {@code findByIdAndDoctorId}，禁止“先 findById 再内存比较”。</p>
 */
public interface OrderRepository {

    Optional<ConsultationOrder> findById(Long id);

    Optional<ConsultationOrder> findByIdAndPatientId(Long id, Long patientId);

    Optional<ConsultationOrder> findByIdAndDoctorId(Long id, Long doctorId);

    /**
     * 插入新订单，返回数据库生成的主键。
     */
    Long insert(ConsultationOrder order);

    /**
     * 按 {@code id + version} 条件更新，返回是否更新成功。
     *
     * @param expectedVersion 调用领域方法前的版本号；影响行数为 0 时由 application 层抛 40902
     */
    boolean updateWithVersion(ConsultationOrder order, int expectedVersion);

    /**
     * 定时任务扫描：查询某状态下创建/支付时间早于阈值的订单。
     */
    List<ConsultationOrder> findForTimeout(OrderStatus status, LocalDateTime before, int limit);
}
