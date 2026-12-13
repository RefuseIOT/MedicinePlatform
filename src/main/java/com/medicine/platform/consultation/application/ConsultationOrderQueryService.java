package com.medicine.platform.consultation.application;

import java.util.function.Supplier;

import com.medicine.platform.common.api.ErrorCode;
import com.medicine.platform.common.api.PageQuery;
import com.medicine.platform.common.api.PageResponse;
import com.medicine.platform.common.exception.BizException;
import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.common.security.Role;
import com.medicine.platform.consultation.domain.ConsultationOrder;
import com.medicine.platform.consultation.domain.OrderStatus;
import com.medicine.platform.consultation.domain.RefundStatus;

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
     * 查询订单详情。
     *
     * <p>患者/医生按归属条件查询：查不到即 403/40301，无法区分「别人的订单」与「订单不存在」，
     * 避免用 ID 探测资源；管理员本身有全量可见性，查不到才是真的不存在，返回 404/40401。
     * 见 ADR-012。</p>
     */
    public ConsultationOrder getOrder(CurrentUser currentUser, Long id) {
        Owner owner = ownerOf(currentUser);
        Supplier<BizException> onMissing = currentUser.role() == Role.ADMIN
                ? () -> new BizException(ErrorCode.NOT_FOUND)
                : BizException::accessDenied;
        return orderQueryPort.findOrder(id, owner.patientId(), owner.doctorId())
                .orElseThrow(onMissing);
    }

    public PageResponse<ConsultationOrder> refunds(CurrentUser user, RefundStatus status, String keyword,
                                                   int page, int size) {
        if (user.role() != Role.ADMIN) {
            throw BizException.accessDenied();
        }
        return orderQueryPort.refunds(status, keyword.trim(), PageQuery.of(page, size));
    }

    public RefundSummary refundSummary(CurrentUser user) {
        if (user.role() != Role.ADMIN) {
            throw BizException.accessDenied();
        }
        return orderQueryPort.refundSummary();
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
