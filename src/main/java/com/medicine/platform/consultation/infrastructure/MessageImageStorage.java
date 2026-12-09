package com.medicine.platform.consultation.infrastructure;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import com.medicine.platform.common.api.ErrorCode;
import com.medicine.platform.common.exception.BizException;

/**
 * 问诊图片存储：按订单分目录落在本地磁盘，文件名用 UUID。
 *
 * <p>安全约束：只接受 jpg/png/webp，单文件 ≤ 5 MB；文件名由服务端生成，
 * 客户端传来的名字一律不参与路径拼接，读取时再用正则和白名单二次校验，
 * 防止 {@code ../} 穿越到存储根目录之外。</p>
 */
@Component
public class MessageImageStorage {

    private static final Set<String> ALLOWED_TYPES = Set.of(
            MediaType.IMAGE_JPEG_VALUE, MediaType.IMAGE_PNG_VALUE, "image/webp");
    private static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final Pattern FILE_NAME = Pattern.compile("^[0-9a-fA-F-]{36}\\.(jpg|png|webp)$");

    private final Path root;

    public MessageImageStorage(@Value("${storage.messages-dir:./storage/messages}") String directory) {
        this.root = Paths.get(directory).toAbsolutePath().normalize();
    }

    /**
     * 保存图片，返回入库用的相对文件名（不含订单目录）。
     */
    public String store(Long orderId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST.getCode(), "请选择要发送的图片");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new BizException(ErrorCode.BAD_REQUEST.getCode(), "图片不能超过 5 MB");
        }
        String contentType = file.getContentType() == null ? "" : file.getContentType().toLowerCase();
        if (!ALLOWED_TYPES.contains(contentType)) {
            throw new BizException(ErrorCode.BAD_REQUEST.getCode(), "只支持 jpg / png / webp 图片");
        }
        String extension = switch (contentType) {
            case MediaType.IMAGE_PNG_VALUE -> "png";
            case "image/webp" -> "webp";
            default -> "jpg";
        };
        String fileName = UUID.randomUUID() + "." + extension;
        Path directory = root.resolve(String.valueOf(orderId));
        try {
            Files.createDirectories(directory);
            try (InputStream input = file.getInputStream()) {
                Files.copy(input, directory.resolve(fileName), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            throw new BizException(ErrorCode.INTERNAL_ERROR.getCode(), "图片保存失败，请稍后重试");
        }
        return fileName;
    }

    /**
     * 读取图片；文件名不合法或路径逃出存储根目录都按 404 处理，不暴露文件系统结构。
     */
    public Path load(Long orderId, String fileName) {
        if (fileName == null || !FILE_NAME.matcher(fileName).matches()) {
            throw new BizException(ErrorCode.NOT_FOUND);
        }
        Path path = root.resolve(String.valueOf(orderId)).resolve(fileName).normalize();
        if (!path.startsWith(root) || !Files.isRegularFile(path)) {
            throw new BizException(ErrorCode.NOT_FOUND);
        }
        return path;
    }

    public MediaType contentTypeOf(String fileName) {
        if (fileName.endsWith(".png")) {
            return MediaType.IMAGE_PNG;
        }
        if (fileName.endsWith(".webp")) {
            return MediaType.parseMediaType("image/webp");
        }
        return MediaType.IMAGE_JPEG;
    }
}
