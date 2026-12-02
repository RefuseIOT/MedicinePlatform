package com.medicine.platform.common.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;

import com.medicine.platform.common.api.ErrorCode;
import com.medicine.platform.common.exception.BizException;

/**
 * 领域层参数与不变式断言。
 *
 * <p>领域对象只依赖 JDK 与本类，不依赖 Spring / MyBatis。所有失败都转换为
 * {@link BizException}，由接口层的全局异常处理器统一映射为 400/403/409。</p>
 */
public final class DomainAssert {

    /** DECIMAL(10,2) 能表示的最大金额。 */
    private static final BigDecimal MAX_MONEY = new BigDecimal("99999999.99");

    private DomainAssert() {
    }

    public static BizException invalid(String message) {
        return new BizException(ErrorCode.INVALID_ARGUMENT.getCode(), message);
    }

    public static BizException forbidden(String message) {
        return new BizException(ErrorCode.FORBIDDEN.getCode(), message);
    }

    public static BizException conflict(String message) {
        return new BizException(ErrorCode.CONFLICT.getCode(), message);
    }

    public static void notNull(Object value, String message) {
        if (value == null) {
            throw invalid(message);
        }
    }

    public static void isTrue(boolean condition, String message) {
        if (!condition) {
            throw invalid(message);
        }
    }

    /**
     * 校验必填文本并返回去掉首尾空白后的值。
     */
    public static String text(String value, String field, int minLength, int maxLength) {
        if (value == null || value.isBlank()) {
            throw invalid(field + "不能为空");
        }
        String trimmed = value.trim();
        int length = trimmed.length();
        if (length < minLength || length > maxLength) {
            throw invalid(field + "长度需在 " + minLength + "～" + maxLength + " 字之间");
        }
        return trimmed;
    }

    /**
     * 校验可选文本：空值返回 {@code null}，否则去空白并校验最大长度。
     */
    public static String optionalText(String value, String field, int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw invalid(field + "长度不能超过 " + maxLength + " 字");
        }
        return trimmed;
    }

    public static void range(int value, int min, int max, String field) {
        if (value < min || value > max) {
            throw invalid(field + "需在 " + min + "～" + max + " 之间");
        }
    }

    public static void positive(Long value, String field) {
        if (value == null || value <= 0) {
            throw invalid(field + "必须为正整数");
        }
    }

    /**
     * 校验金额：非空、非负、最多两位小数、不超过 DECIMAL(10,2) 上限，并统一为两位小数。
     */
    public static BigDecimal money(BigDecimal value, String field) {
        if (value == null) {
            throw invalid(field + "不能为空");
        }
        if (value.stripTrailingZeros().scale() > 2) {
            throw invalid(field + "最多保留两位小数");
        }
        BigDecimal normalized = value.setScale(2, RoundingMode.HALF_UP);
        if (normalized.signum() < 0) {
            throw invalid(field + "不能为负数");
        }
        if (normalized.compareTo(MAX_MONEY) > 0) {
            throw invalid(field + "超出允许范围");
        }
        return normalized;
    }

    public static <T> void maxSize(Collection<T> values, int max, String field) {
        if (values != null && values.size() > max) {
            throw invalid(field + "最多 " + max + " 条");
        }
    }
}
