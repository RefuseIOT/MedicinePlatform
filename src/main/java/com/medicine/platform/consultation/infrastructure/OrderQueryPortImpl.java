package com.medicine.platform.consultation.infrastructure;

import java.util.List;
import java.util.Optional;

import com.medicine.platform.common.api.PageResponse;
import com.medicine.platform.consultation.application.OrderQueryPort;
import com.medicine.platform.consultation.domain.ConsultationOrder;
import com.medicine.platform.consultation.domain.OrderStatus;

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
        long total = consultationOrderMapper.countOrders(patientId, doctorId, status);
        int offset = (page - 1) * size;
        List<ConsultationOrder> items = consultationOrderMapper.listOrders(
                patientId, doctorId, status, offset, size);
        return PageResponse.of(items, page, size, (int) total);
    }

    @Override
    public Optional<ConsultationOrder> findOrder(Long id, Long patientId, Long doctorId) {
        return Optional.ofNullable(consultationOrderMapper.findOrder(id, patientId, doctorId));
    }
}
