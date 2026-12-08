package com.medicine.platform.common.api;

/**
 * 分页参数值对象：统一钳制页码与每页条数。
 *
 * <p>背景：MySQL 不接受负的 {@code OFFSET}，若调用方传入 {@code page<=0} 或负的 {@code size}，
 * 直接拼 SQL 会报 {@code SQLSyntaxErrorException} 并返回 500。所有分页接口在进入应用服务时
 * 都应先经过本类钳制，保证「页码至少为 1、每页条数落在 [1, MAX_SIZE]」。</p>
 *
 * <p>见《API 接口规范》§1.2。</p>
 */
public record PageQuery(int page, int size) {

    /** 默认页码。 */
    public static final int DEFAULT_PAGE = 1;

    /** 默认每页条数。 */
    public static final int DEFAULT_SIZE = 20;

    /** 每页条数上限，避免一次拉取过多数据。 */
    public static final int MAX_SIZE = 100;

    public PageQuery {
        page = Math.max(page, DEFAULT_PAGE);
        size = Math.min(Math.max(size, 1), MAX_SIZE);
    }

    /**
     * 构造分页参数，非法输入自动钳制到合法区间。
     */
    public static PageQuery of(int page, int size) {
        return new PageQuery(page, size);
    }

    /**
     * 计算 SQL 偏移量。用 {@code long} 相乘并封顶到 {@code Integer.MAX_VALUE}，
     * 避免 {@code (page - 1) * size} 先溢出成负数再传给 LIMIT/OFFSET。
     */
    public long offset() {
        long value = (long) (page - 1) * size;
        return Math.min(value, Integer.MAX_VALUE);
    }

    /**
     * 把 long 型总数安全收敛为 int，供响应体使用（超上限时截断而非溢出成负数）。
     */
    public int total(long total) {
        return (int) Math.min(total, Integer.MAX_VALUE);
    }
}
