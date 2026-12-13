package com.medicine.platform.consultation.infrastructure;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.medicine.platform.common.api.PageResponse;
import com.medicine.platform.consultation.application.MessageQueryPort;
import com.medicine.platform.consultation.domain.ConsultationMessage;

import org.springframework.stereotype.Repository;

/**
 * 问诊消息查询端口实现：委托 MyBatis Mapper 读取 MySQL。
 */
@Repository
public class MessageQueryPortImpl implements MessageQueryPort {

    private final MessageMapper messageMapper;

    public MessageQueryPortImpl(MessageMapper messageMapper) {
        this.messageMapper = messageMapper;
    }

    @Override
    public PageResponse<ConsultationMessage> listMessages(Long orderId, int page, int size) {
        long total = messageMapper.countByOrderId(orderId);
        int offset = (page - 1) * size;
        List<ConsultationMessage> items = messageMapper.listByOrderId(orderId, offset, size);
        return PageResponse.of(items, page, size, (int) total);
    }

    @Override
    public List<ConsultationMessage> window(Long orderId, Long cursor, boolean forward, int size) {
        var rows = new ArrayList<>(messageMapper.window(orderId, cursor, forward, size));
        if (!forward) {
            Collections.reverse(rows);
        }
        return rows;
    }
}
