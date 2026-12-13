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

    /** 在下单事务中串行化同一患者的请求，再检查该医患组合是否有未结束订单。 */
    boolean hasActiveOrderForUpdate(Long patientId, Long doctorId);

    Optional<ConsultationOrder> findById(Long id);

    Optional<ConsultationOrder> findByIdAndPatientId(Long id, Long patientId);

    Optional<ConsultationOrder> findByIdAndDoctorId(Long id, Long doctorId);

    /** 在事务内锁定订单，与结束问诊、创建处方和发送消息串行。 */
    Optional<ConsultationOrder> findByIdAndDoctorIdForUpdate(Long id, Long doctorId);

    Optional<ConsultationOrder> findByIdAndPatientIdForUpdate(Long id, Long patientId);

    /**
     * 插入新订单，返回数据库生成的主键。
     */
    Long insert(ConsultationOrder order);

    /**
     * 按 {@code id + expectedStatus + expectedVersion} 条件更新，返回是否更新成功。
     *
     * <p>{@code expectedStatus} 必须是<b>调用领域迁移方法前</b>的状态：领域方法会把
     * 聚合内的 {@code status} 改成目标状态，仓储不能用 {@code order.getStatus()}
     * 去匹配旧行。application 需要先保存旧状态。</p>
     *
     * @param expectedStatus  迁移前的旧状态
     * @param expectedVersion 调用领域方法前的版本号；影响行数为 0 时由 application 层抛 40902
     */
    boolean updateWithVersion(ConsultationOrder order, OrderStatus expectedStatus, int expectedVersion);

    /**
     * 定时任务扫描：查询某状态下创建/支付时间早于阈值的订单。
     */
    List<ConsultationOrder> findForTimeout(OrderStatus status, LocalDateTime before, int limit);
}
