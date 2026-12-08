package com.medicine.platform.consultation.interfaces;

import com.medicine.platform.common.api.ApiResponse;
import com.medicine.platform.common.api.PageResponse;
import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.consultation.application.MessageAppService;
import com.medicine.platform.consultation.domain.ConsultationMessage;
import com.medicine.platform.consultation.interfaces.dto.CreateMessageRequest;
import com.medicine.platform.consultation.interfaces.dto.MessageVO;

import jakarta.validation.Valid;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 问诊消息接口。见《API 接口规范》§5.5。
 */
@RestController
@RequestMapping("/api/v1/consultation-orders/{orderId}/messages")
public class MessageController {

    private static final int MAX_SIZE = 100;

    private final MessageAppService messageAppService;

    public MessageController(MessageAppService messageAppService) {
        this.messageAppService = messageAppService;
    }

    /**
     * 分页查询订单消息。
     */
    @GetMapping
    public ApiResponse<PageResponse<MessageVO>> list(
            @PathVariable Long orderId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "50") int size,
            @AuthenticationPrincipal CurrentUser currentUser) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), MAX_SIZE);
        PageResponse<ConsultationMessage> result = messageAppService.listMessages(
                currentUser, orderId, safePage, safeSize);
        return ApiResponse.ok(PageResponse.of(
                result.items().stream().map(MessageVO::from).toList(),
                result.page(), result.size(), result.total()));
    }

    /**
     * 发送消息。
     */
    @PostMapping
    public ApiResponse<MessageVO> send(@PathVariable Long orderId,
                                       @Valid @RequestBody CreateMessageRequest request,
                                       @AuthenticationPrincipal CurrentUser currentUser) {
        ConsultationMessage message = messageAppService.sendMessage(
                currentUser, orderId, request.messageType(), request.content(), request.imagePath());
        return ApiResponse.ok(MessageVO.from(message));
    }
}
