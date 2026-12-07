package com.medicine.platform.consultation.infrastructure;

import java.util.List;

import com.medicine.platform.consultation.domain.ConsultationMessage;
import com.medicine.platform.consultation.domain.MessageRepository;

import org.springframework.stereotype.Repository;

/**
 * 问诊消息仓储实现：委托 MyBatis Mapper 访问 MySQL。
 */
@Repository
public class MessageRepositoryImpl implements MessageRepository {

    private final MessageMapper messageMapper;

    public MessageRepositoryImpl(MessageMapper messageMapper) {
        this.messageMapper = messageMapper;
    }

    @Override
    public Long append(ConsultationMessage message) {
        messageMapper.append(message);
        return message.getId();
    }

    @Override
    public List<ConsultationMessage> listByOrderId(Long orderId, int limit, int offset) {
        return messageMapper.listByOrderId(orderId, offset, limit);
    }
}
