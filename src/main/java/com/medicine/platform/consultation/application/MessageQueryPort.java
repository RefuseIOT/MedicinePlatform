package com.medicine.platform.consultation.application;

import java.util.List;

import com.medicine.platform.common.api.PageResponse;
import com.medicine.platform.consultation.domain.ConsultationMessage;

/**
 * 问诊消息查询端口（读模型），由 infrastructure 层用 MyBatis 实现。
 */
public interface MessageQueryPort {

    /**
     * 按订单分页查询消息，sent_at、id 升序。
     */
    PageResponse<ConsultationMessage> listMessages(Long orderId, int page, int size);

    List<ConsultationMessage> window(Long orderId, Long cursor, boolean forward, int size);
}
