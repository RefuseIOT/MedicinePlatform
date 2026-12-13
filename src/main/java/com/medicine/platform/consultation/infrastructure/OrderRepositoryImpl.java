package com.medicine.platform.consultation.infrastructure;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import com.medicine.platform.common.exception.BizException;
import com.medicine.platform.consultation.domain.ConsultationOrder;
import com.medicine.platform.consultation.domain.OrderRepository;
import com.medicine.platform.consultation.domain.OrderStatus;

import org.springframework.stereotype.Repository;

/**
 * 问诊订单仓储实现：委托 MyBatis Mapper 访问 MySQL。
 */
@Repository
public class OrderRepositoryImpl implements OrderRepository {

    private final ConsultationOrderMapper consultationOrderMapper;

    public OrderRepositoryImpl(ConsultationOrderMapper consultationOrderMapper) {
        this.consultationOrderMapper = consultationOrderMapper;
    }

    @Override
    public Optional<ConsultationOrder> findById(Long id) {
        return Optional.ofNullable(consultationOrderMapper.findById(id));
    }

    @Override
    public Optional<ConsultationOrder> findByIdAndPatientId(Long id, Long patientId) {
        return Optional.ofNullable(consultationOrderMapper.findByIdAndPatientId(id, patientId, false));
    }

    @Override
    public Optional<ConsultationOrder> findByIdAndDoctorId(Long id, Long doctorId) {
        return Optional.ofNullable(consultationOrderMapper.findByIdAndDoctorId(id, doctorId, false));
    }

    @Override
    public Optional<ConsultationOrder> findByIdAndDoctorIdForUpdate(Long id, Long doctorId) {
        return Optional.ofNullable(consultationOrderMapper.findByIdAndDoctorId(id, doctorId, true));
    }

    @Override
    public Optional<ConsultationOrder> findByIdAndPatientIdForUpdate(Long id, Long patientId) {
        return Optional.ofNullable(consultationOrderMapper.findByIdAndPatientId(id, patientId, true));
    }

    @Override
    public boolean hasActiveOrderForUpdate(Long patientId, Long doctorId) {
        if (consultationOrderMapper.lockActivePatient(patientId) == null) {
            throw BizException.accessDenied();
        }
        return consultationOrderMapper.hasActiveOrder(patientId, doctorId);
    }

    @Override
    public Long insert(ConsultationOrder order) {
        consultationOrderMapper.insert(order);
        return order.getId();
    }

    @Override
    public boolean updateWithVersion(ConsultationOrder order, OrderStatus expectedStatus, int expectedVersion) {
        return consultationOrderMapper.updateWithVersion(order, expectedStatus, expectedVersion) > 0;
    }

    @Override
    public List<ConsultationOrder> findForTimeout(OrderStatus status, LocalDateTime before, int limit) {
        return consultationOrderMapper.findForTimeout(status, before, limit);
    }
}
