package com.medicine.platform.consultation.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;

import com.medicine.platform.common.exception.BizException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

/**
 * 问诊图片存储的安全约束：文件头识别、大小上限、路径穿越防护。
 */
class MessageImageStorageTest {

    private static final byte[] PNG = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52};
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0,
            0x00, 0x10, 0x4A, 0x46, 0x49, 0x46};
    private static final byte[] WEBP = {'R', 'I', 'F', 'F', 0x24, 0x00, 0x00, 0x00,
            'W', 'E', 'B', 'P', 'V', 'P', '8', ' '};

    @TempDir
    Path directory;

    private MessageImageStorage storage;

    @BeforeEach
    void setUp() {
        storage = new MessageImageStorage(directory.toString());
    }

    @Test
    @DisplayName("合法 PNG 按文件头识别为 png 并落盘")
    void storesPngBySignature() throws Exception {
        String fileName = storage.store(7L, new MockMultipartFile("file", "x.png", "image/png", PNG));

        assertThat(fileName).matches("^[0-9a-fA-F-]{36}\\.png$");
        assertThat(Files.exists(directory.resolve("7").resolve(fileName))).isTrue();
        assertThat(storage.load(7L, fileName)).isEqualTo(directory.resolve("7").resolve(fileName));
    }

    @Test
    @DisplayName("JPEG/WebP 均按文件头得到正确扩展名")
    void detectsJpegAndWebp() {
        assertThat(storage.store(7L, new MockMultipartFile("file", "x.jpg", "image/jpeg", JPEG)))
                .endsWith(".jpg");
        assertThat(storage.store(7L, new MockMultipartFile("file", "x.webp", "image/webp", WEBP)))
                .endsWith(".webp");
    }

    @Test
    @DisplayName("伪装成 image/png 的文本被拒绝")
    void rejectsSpoofedContentType() {
        MockMultipartFile fake = new MockMultipartFile("file", "x.png", "image/png",
                "not an image".getBytes());

        assertThatThrownBy(() -> storage.store(7L, fake))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不是有效的 jpg / png / webp 图片");
    }

    @Test
    @DisplayName("不支持的 Content-Type 被拒绝")
    void rejectsUnsupportedContentType() {
        MockMultipartFile gif = new MockMultipartFile("file", "x.gif", "image/gif", PNG);

        assertThatThrownBy(() -> storage.store(7L, gif))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("只支持 jpg / png / webp 图片");
    }

    @Test
    @DisplayName("超过 5 MB 的图片被拒绝")
    void rejectsOversizedFile() {
        byte[] oversized = new byte[5 * 1024 * 1024 + 1];
        System.arraycopy(PNG, 0, oversized, 0, PNG.length);

        assertThatThrownBy(() -> storage.store(7L, new MockMultipartFile("file", "x.png", "image/png", oversized)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("5 MB");
    }

    @Test
    @DisplayName("非法文件名与路径穿越都按 404 处理")
    void rejectsIllegalFileName() {
        assertThatThrownBy(() -> storage.load(7L, "../../application-local.yml"))
                .isInstanceOfSatisfying(BizException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(40401));
        assertThatThrownBy(() -> storage.load(7L, "not-a-uuid.png"))
                .isInstanceOfSatisfying(BizException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(40401));
    }
}
