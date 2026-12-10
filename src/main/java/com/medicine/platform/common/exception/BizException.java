package com.medicine.platform.common.exception;

import com.medicine.platform.common.api.ErrorCode;

/**
 * 业务异常：携带业务错误码与可选的补充数据，由 {@link GlobalExceptionHandler} 统一转换。
 */
public class BizException extends RuntimeException {

    /** 归属类越权的统一提示：不区分「不属于你」与「不存在」。 */
    public static final String ACCESS_DENIED_MESSAGE = "无权访问或资源不存在";

    private final int code;
    private final Object data;

    public BizException(ErrorCode errorCode) {
        this(errorCode, null);
    }

    public BizException(ErrorCode errorCode, Object data) {
        super(errorCode.getMessage());
        this.code = errorCode.getCode();
        this.data = data;
    }

    public BizException(int code, String message) {
        this(code, message, null);
    }

    public BizException(int code, String message, Object data) {
        super(message);
        this.code = code;
        this.data = data;
    }

    /**
     * 归属越权异常：按 ADR-012 统一返回 403/40301。
     *
     * <p>提示语刻意不区分「无权访问」与「不存在」，所以调用方必须用
     * 「归属条件进 SQL」的查询，查不到就直接抛本异常，不能先查全量再在内存里比较归属。</p>
     */
    public static BizException accessDenied() {
        return new BizException(ErrorCode.FORBIDDEN.getCode(), ACCESS_DENIED_MESSAGE);
    }

    public int getCode() {
        return code;
    }

    public Object getData() {
        return data;
    }
}
