package com.medicine.platform.consultation.application;

import java.util.Optional;

import com.medicine.platform.common.api.PageQuery;
import com.medicine.platform.common.api.PageResponse;
import com.medicine.platform.consultation.domain.ConsultationOrder;
import com.medicine.platform.consultation.domain.OrderStatus;
import com.medicine.platform.consultation.domain.RefundStatus;

/**
 * 问诊订单查询端口（读模型），由 infrastructure 层实现，只提供列表与详情查询。
 */
public interface OrderQueryPort {

    /**
     * 按归属与状态分页查询订单，created_at 倒序。
     */
    PageResponse<ConsultationOrder> listOrders(Long patientId, Long doctorId, OrderStatus status, int page, int size);

    /**
     * 按主键与归属查询单个订单。
     */
    Optional<ConsultationOrder> findOrder(Long id, Long patientId, Long doctorId);

    PageResponse<ConsultationOrder> refunds(RefundStatus status, String keyword, PageQuery paging);

    RefundSummary refundSummary();
}
