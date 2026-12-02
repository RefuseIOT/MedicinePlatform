package com.medicine.platform.common.exception;

import com.medicine.platform.common.api.ErrorCode;

/**
 * 业务异常：携带业务错误码与可选的补充数据，由接口层的全局异常处理器统一转换。
 *
 * <p>领域层只依赖本异常与 {@link ErrorCode}，不依赖 Spring / MyBatis。</p>
 */
public class BizException extends RuntimeException {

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

    public int getCode() {
        return code;
    }

    public Object getData() {
        return data;
    }
}
