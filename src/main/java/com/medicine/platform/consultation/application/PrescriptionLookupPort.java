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

    /**
     * 是否存在仍未处理的处方（DRAFT/PENDING_REVIEW/REJECTED）。
     * 结束问诊前如果有这类处方，不能勾“无需处方”，也不能直接结束，必须先提交/审核/驳回处理/作废。
     */
    boolean hasUnresolvedPrescription(Long orderId);
}
