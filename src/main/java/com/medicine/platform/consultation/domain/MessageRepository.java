package com.medicine.platform.consultation.domain;

import java.util.List;

/**
 * 问诊消息仓储端口。只追加，不修改历史消息。
 */
public interface MessageRepository {

    /**
     * 追加消息，返回数据库生成的主键。
     */
    Long append(ConsultationMessage message);

    /**
     * 按订单查询消息，按发送时间升序；分页由 application 层控制。
     */
    List<ConsultationMessage> listByOrderId(Long orderId);
}
