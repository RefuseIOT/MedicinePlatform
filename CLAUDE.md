# MedicinePlatform 后端约定

技术栈：Java 21 / Spring Boot 3.5 / MyBatis / MySQL 8 / Maven。
构建必须用 JDK 21（JAVA_HOME=C:\develop\Java\jdk-21），不要用 25。

## 分层（com.medicine.platform.<模块>.<层>）
- interfaces：Controller + DTO，只做协议转换和参数校验，返回 ApiResponse
- application：用例编排、@Transactional、权限与幂等
- domain：实体、值对象、状态机、仓储接口。状态只能通过领域方法修改
- infrastructure：MyBatis Mapper + Repository 实现
- common：响应、错误码、安全上下文，不允许依赖业务模块

## 硬性规则
1. 不改 domain 层已有的实体和测试；确需改行为时先改测试，并说明原因。
2. 状态变更必须调用领域方法，禁止在 Service/Controller 里直接 set 状态再 update。
3. 状态更新带 `WHERE id=? AND status=? AND version=?`，影响行数为 0 抛 BizException(ErrorCode.VERSION_CONFLICT)。
4. 归属校验写进 SQL（findByIdAndPatientId 等），禁止先查再内存比对。
5. 错误码只用 common/api/ErrorCode 里已有的，不够就新增枚举项，禁止硬编码数字。
6. 不改 pom.xml、不新增依赖，除非我明确要求。
7. 不改 docs/ 和其他模块；不执行 git push、git rebase、删分支。
8. 不提交 target/、.vscode/、*.log。

## 风格
- 构造器注入，不用字段 @Autowired
- public 类和 public 方法写一句中文 Javadoc
- 4 空格缩进；import 分组 java / 第三方 / com.medicine
- 查询返回 Optional，列表返回空集合而不是 null