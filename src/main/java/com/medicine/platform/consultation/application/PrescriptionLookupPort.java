package com.medicine.platform.consultation.application;

/**
 * 处方可用性查询端口（端口倒置）。
 *
 * <p>结束问诊需要判断“订单是否已有待核销/已核销处方”。consultation 模块不 import
 * prescription 模块的任何类，只依赖本接口；由 prescription 模块的 infrastructure
 * 提供实现并注册为 Spring Bean，编译期依赖保持 {@code prescription → consultation} 单向。</p>
 */
public interface PrescriptionLookupPort {

    /**
     * @param orderId 问诊订单 ID
     * @return 该订单是否已有待核销（PENDING_DISPENSING）或已核销（DISPENSED）处方
     */
    boolean hasPrescriptionForFinish(Long orderId);
}
