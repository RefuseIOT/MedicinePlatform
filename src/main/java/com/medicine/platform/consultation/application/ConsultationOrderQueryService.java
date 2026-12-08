package com.medicine.platform.consultation.application;

import com.medicine.platform.common.api.ErrorCode;
import com.medicine.platform.common.api.PageQuery;
import com.medicine.platform.common.api.PageResponse;
import com.medicine.platform.common.exception.BizException;
import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.consultation.domain.ConsultationOrder;
import com.medicine.platform.consultation.domain.OrderStatus;

import org.springframework.stereotype.Service;

/**
 * 问诊订单查询应用服务：按角色决定归属条件，组装分页与详情。
 */
@Service
public class ConsultationOrderQueryService {

    private final OrderQueryPort orderQueryPort;

    public ConsultationOrderQueryService(OrderQueryPort orderQueryPort) {
        this.orderQueryPort = orderQueryPort;
    }

    /**
     * 分页查询订单：患者按本人、医生按接诊、管理员不限，created_at 倒序。
     */
    public PageResponse<ConsultationOrder> listOrders(CurrentUser currentUser, String status, int page, int size) {
        Owner owner = ownerOf(currentUser);
        OrderStatus statusEnum = parseStatus(status);
        PageQuery paging = PageQuery.of(page, size);
        return orderQueryPort.listOrders(owner.patientId(), owner.doctorId(), statusEnum,
                paging.page(), paging.size());
    }

    /**
     * 查询订单详情，越权或不存在统一返回 40401。
     */
    public ConsultationOrder getOrder(CurrentUser currentUser, Long id) {
        Owner owner = ownerOf(currentUser);
        return orderQueryPort.findOrder(id, owner.patientId(), owner.doctorId())
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND));
    }

    private Owner ownerOf(CurrentUser user) {
        return switch (user.role()) {
            case PATIENT -> new Owner(user.userId(), null);
            case DOCTOR -> new Owner(null, user.userId());
            case ADMIN -> new Owner(null, null);
            default -> throw new BizException(ErrorCode.FORBIDDEN);
        };
    }

    private OrderStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return OrderStatus.valueOf(status);
        } catch (IllegalArgumentException ex) {
            throw new BizException(ErrorCode.BAD_REQUEST.getCode(), "无效的订单状态");
        }
    }

    private record Owner(Long patientId, Long doctorId) {
    }
}
