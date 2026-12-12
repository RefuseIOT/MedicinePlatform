package com.medicine.platform.consultation.interfaces;

import java.util.List;
import java.util.Map;

import com.medicine.platform.common.api.ApiResponse;
import com.medicine.platform.common.api.PageResponse;
import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.consultation.application.MessageAppService;
import com.medicine.platform.consultation.domain.ConsultationMessage;
import com.medicine.platform.consultation.infrastructure.MessageImageStorage;
import com.medicine.platform.consultation.interfaces.dto.CreateMessageRequest;
import com.medicine.platform.consultation.interfaces.dto.MessageVO;

import jakarta.validation.Valid;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 问诊消息接口。见《API 接口规范》§5.5。
 */
@RestController
@RequestMapping("/api/v1/consultation-orders/{orderId}/messages")
public class MessageController {

    private static final int MAX_SIZE = 100;

    private final MessageAppService messageAppService;
    private final MessageImageStorage imageStorage;

    public MessageController(MessageAppService messageAppService, MessageImageStorage imageStorage) {
        this.messageAppService = messageAppService;
        this.imageStorage = imageStorage;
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

    /** Without a cursor return the latest window. All responses are chronological. */
    @GetMapping("/window")
    public ApiResponse<List<MessageVO>> window(@PathVariable Long orderId,
            @RequestParam(required = false) Long cursor,
            @RequestParam(defaultValue = "false") boolean forward,
            @RequestParam(defaultValue = "50") int size,
            @AuthenticationPrincipal CurrentUser currentUser) {
        var rows = messageAppService.window(currentUser, orderId, cursor, forward,
                Math.min(Math.max(size, 1), MAX_SIZE));
        return ApiResponse.ok(rows.stream().map(MessageVO::from).toList());
    }

    /**
     * 上传问诊图片：先校验参与者与订单状态，再落盘，返回 sendMessage 要用的文件名。
     */
    @PostMapping(value = "/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<Map<String, String>> uploadImage(@PathVariable Long orderId,
                                                       @RequestParam("file") MultipartFile file,
                                                       @AuthenticationPrincipal CurrentUser currentUser) {
        messageAppService.requireWritableOrder(currentUser, orderId);
        return ApiResponse.ok(Map.of("imagePath", imageStorage.store(orderId, file)));
    }

    /**
     * 读取问诊图片：只有订单参与者能取，文件名由服务端白名单校验。
     */
    @GetMapping("/images/{fileName}")
    public ResponseEntity<Resource> image(@PathVariable Long orderId,
                                          @PathVariable String fileName,
                                          @AuthenticationPrincipal CurrentUser currentUser) {
        messageAppService.requireParticipant(currentUser, orderId);
        return ResponseEntity.ok()
                .contentType(imageStorage.contentTypeOf(fileName))
                // 用户上传文件按下载内容返回时显式禁用 MIME 嗅探，避免内容被当作 HTML/脚本执行
                .header("X-Content-Type-Options", "nosniff")
                .body(new FileSystemResource(imageStorage.load(orderId, fileName)));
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
