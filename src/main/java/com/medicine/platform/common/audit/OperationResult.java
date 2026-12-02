package com.medicine.platform.common.audit;

/**
 * 操作日志结果。
 */
public enum OperationResult {

    SUCCESS("成功"),
    FAILURE("失败");

    private final String label;

    OperationResult(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
