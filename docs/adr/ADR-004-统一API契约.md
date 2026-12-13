# ADR-004 统一API契约

**背景**　Web 和小程序需要一致的成功结果、分页和失败反馈。

**决策**　业务接口位于 /api/v1，使用 code、message、data、traceId，分页返回 items、page、size、total。

**影响**　处理 HTTP 204、图片流和健康检查时不套用业务响应解包。traceId 供请求排查，不能假定审计已关联。
