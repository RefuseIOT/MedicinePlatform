package com.medicine.platform.consultation.interfaces.dto;

import com.medicine.platform.consultation.domain.MessageType;

import jakarta.validation.constraints.NotNull;

/**
 * 发送问诊消息请求体。TEXT 传 content，IMAGE 传 imagePath（本期不上传文件）。
 */
public record CreateMessageRequest(
        @NotNull(message = "消息类型不能为空") MessageType messageType,
        String content,
        String imagePath) {
}
