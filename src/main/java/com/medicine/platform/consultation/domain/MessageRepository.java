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
     * 按订单查询消息，按 {@code sent_at, id} 升序；分页条件下推到 SQL。
     * 追加 {@code id} 作为第二排序键，避免同一毫秒的消息在翻页时重复或漏读。
     *
     * @param limit  最多返回条数，必须大于 0
     * @param offset 跳过条数，必须大于等于 0
     */
    List<ConsultationMessage> listByOrderId(Long orderId, int limit, int offset);
}
