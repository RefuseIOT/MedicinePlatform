package com.medicine.platform.consultation.infrastructure;

import java.util.List;
import java.util.Optional;

import com.medicine.platform.common.api.PageQuery;
import com.medicine.platform.common.api.PageResponse;
import com.medicine.platform.consultation.application.OrderQueryPort;
import com.medicine.platform.consultation.application.RefundSummary;
import com.medicine.platform.consultation.domain.ConsultationOrder;
import com.medicine.platform.consultation.domain.OrderStatus;
import com.medicine.platform.consultation.domain.RefundStatus;

import org.springframework.stereotype.Repository;

/**
 * 问诊订单查询端口实现：委托 MyBatis Mapper 读取 MySQL。
 */
@Repository
public class OrderQueryPortImpl implements OrderQueryPort {

    private final ConsultationOrderMapper consultationOrderMapper;

    public OrderQueryPortImpl(ConsultationOrderMapper consultationOrderMapper) {
        this.consultationOrderMapper = consultationOrderMapper;
    }

    @Override
    public PageResponse<ConsultationOrder> listOrders(Long patientId, Long doctorId,
                                                      OrderStatus status, int page, int size) {
        PageQuery paging = PageQuery.of(page, size);
        long total = consultationOrderMapper.countOrders(patientId, doctorId, status);
        List<ConsultationOrder> items = consultationOrderMapper.listOrders(
                patientId, doctorId, status, (int) paging.offset(), paging.size());
        return PageResponse.of(items, paging.page(), paging.size(), paging.total(total));
    }

    @Override
    public Optional<ConsultationOrder> findOrder(Long id, Long patientId, Long doctorId) {
        return Optional.ofNullable(consultationOrderMapper.findOrder(id, patientId, doctorId));
    }

    @Override
    public PageResponse<ConsultationOrder> refunds(RefundStatus status, String keyword, PageQuery paging) {
        var rows = consultationOrderMapper.refunds(status, keyword, paging.size(), paging.offset());
        long total = consultationOrderMapper.countRefunds(status, keyword);
        return PageResponse.of(rows, paging.page(), paging.size(), paging.total(total));
    }

    @Override
    public RefundSummary refundSummary() {
        return consultationOrderMapper.refundSummary();
    }
}
