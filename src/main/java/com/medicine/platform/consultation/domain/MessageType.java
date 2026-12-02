package com.medicine.platform.consultation.domain;

/**
 * 问诊消息类型。文本消息存正文，图片消息存上传文件的相对路径。
 */
public enum MessageType {

    TEXT("文本"),
    IMAGE("图片");

    private final String label;

    MessageType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
