# ADR-005 JSON精度策略

**背景**　JavaScript 数字无法精确表示全部 BIGINT，金额还涉及十进制精度。

**决策**　JacksonConfig 将 Long、long 和 BigDecimal 输出为字符串。分页 total 使用 int，枚举使用英文名称。

**影响**　客户端保留 ID 字符串，比较消息游标时避免将长 ID 转成浮点数。金额展示与数值运算分开。
