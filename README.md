# 环境配置

## Java

### jdk 21

下载：https://d10.injdk.cn/openjdk/oraclejdk/21/  中的 jdk-21_windows-x64_bin.exe

### maven 3.9.x

下载：https://maven.apache.org/download.cgi  中的 apache-maven-3.9.16-bin.zip

> maven镜像配置教程 https://maven.aliyun.com/mvn/guide

### Spring boot 3.5.x

会在pom.xml写，版本3.5.16

可以要参考的：[Maven Central: org.springframework.boot:spring-boot-starter-parent:3.5.16](https://central.sonatype.com/artifact/org.springframework.boot/spring-boot-starter-parent/3.5.16)

## Node

### Nodejs 22.x

下载：https://nodejs.org/zh-cn/download 中的 v22.23.4，msi、zip自己按情况选

> 镜像配置：
>
> ```bash
> npm config set registry https://registry.npmmirror.com
> ```

### Vue 3

将会用 npm 管理，lastest即可（3.5.44）

## MySQL 8

8.0.46
下载：https://dev.mysql.com/downloads/mysql/

# S0 初始化

## IDE初始化

以IDEA为例，需要配置 JDK 21，Maven 3.9.16 和 Lombok

- JDK: File → Project Structure → Project Settings → Projects，SDK选择21

- Maven: Settings → Build, Execution, Deployment → Build Tools → Maven，设置 Maven home path 为你安装的maven目录，User settings file 为你安装的maven目录`\conf\settings.xml`
- Lombok: Settings → Build, Execution, Deployment → Compiler → Annotation Processors

## 后端初始化

1. 启动并登录mysql8.0.46服务
2. 在仓库根目录建库并执行初始化脚本：

```
mysql -uroot -p -e "CREATE DATABASE IF NOT EXISTS medicine DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"
mysql -uroot -p --default-character-set=utf8mb4 medicine -e "source src/main/resources/db/init.sql"
```

3. 拷贝 `application-local.example.yml` 为 `application-local.yml`，修改为适合自己机器的配置
   - MySQL 配置
   - 后端服务端口（Swagger 地址随之变化）

> 后续 S1～S4 的数据库脚本统一在仓库根目录执行，使用 `mysql ... -e "source <脚本路径>"` 的形式（PowerShell 与 cmd 通用）；PowerShell 会把 `<` 当作保留运算符，不要使用 `<` 重定向。

## 后端运行

```
mvn spring-boot:run
```

或者用IDEA的运行按钮

### 模拟重置患者密码

此功能默认关闭。使用隔离的演示库时，可用以下命令启动后端。

```sh
mvn spring-boot:run "-Dspring-boot.run.arguments=--demo.password-reset-enabled=true"
```

Web 和微信小程序登录页会显示“忘记密码？”。输入患者手机号并两次填写新密码即可重置。演示流程跳过手机号归属验证，会实际修改已启用患者账号的密码，两端共用新密码。



# S1 准备

## 后端准备

在仓库根目录执行：

```
mysql -uroot -p --default-character-set=utf8mb4 medicine -e "source src/main/resources/db/V1__s1_catalog_consultation.sql"
```

## 前端运行

```
cd frontend
npm run dev
```

将显示前端地址

> 前端组件与视觉遵循 Ant Design 5 设计规范（ant-design-vue 4），主题令牌与交互约定见 `docs/02-design/前端设计规范.md`。

## 患者微信小程序运行

先完成[数据库初始化和升级](src/main/resources/db/README.md)并启动后端。若后端端口不是 `8080`，将 `miniprogram/.env.example` 复制为 `miniprogram/.env.local`，把 `VITE_API_BASE_URL` 的端口改为后端的 `server.port`。

在仓库根目录打开新终端，使用 Node.js 22.12 或更高版本运行以下命令。

```bash
cd miniprogram
npm ci
npm run dev:mp-weixin
```

编译完成后，用微信开发者工具导入仓库下的 `miniprogram/dist/dev/mp-weixin`。AppID 配置和真机调试见[小程序说明](miniprogram/README.md)。

# S2 准备

## 后端准备

在 S1 基础上按顺序执行：

```
mysql -uroot -p --default-character-set=utf8mb4 medicine -e "source src/main/resources/db/V2__s2_prescription.sql"
mysql -uroot -p --default-character-set=utf8mb4 medicine -e "source src/main/resources/db/V5__s2_message_pagination.sql"
```

- `V2` 建药品、问诊消息与处方相关的 5 张表；
- `V5` 只替换消息分页索引，已执行过 V2 的库直接补跑即可。

开发/演示库可再导入 S2 联调种子数据（按业务号判重，可重复执行）：

```
mysql -uroot -p --default-character-set=utf8mb4 medicine -e "source src/main/resources/db/seed/S2__dev_seed.sql"
```

# S3 准备

## 后端准备

在 S2 基础上执行：

```
mysql -uroot -p --default-character-set=utf8mb4 medicine -e "source src/main/resources/db/V6__s3_review_guards.sql"
```

- `V6` 为处方补两条 CHECK（驳回理由 10～500 字、待核销/已核销必须有有效期），并禁止改写流转记录；
- 旧库若已有不合规数据，需先按业务规则修正，再执行 `V6`。

开发/演示库可再导入 S3 审方联调种子数据（可重复执行）：

```
mysql -uroot -p --default-character-set=utf8mb4 medicine -e "source src/main/resources/db/seed/S3__review_seed.sql"
```

# S4 准备

## 后端准备

在 S3 基础上执行：

```
mysql -uroot -p --default-character-set=utf8mb4 medicine -e "source src/main/resources/db/V4__s4_operation_log.sql"
```

- `V4` 建 `operation_log` 审计日志表，登录、订单、处方与账号维护动作会追加记录；
- 该表只追加，管理端仅通过 `/api/v1/admin/audit-logs` 只读查询，不提供修改与删除。

机器预审还需要药品安全字段（V7）：

```
mysql -uroot -p --default-character-set=utf8mb4 medicine -e "source src/main/resources/db/V7__s4_drug_safety.sql"
```

- `V7` 给 `drug` 加剂量、疗程、成分标记与抗菌药分级字段，并按常见成人说明书给演示药品补真实上限；
- 脚本与 V1 一样用「列不存在才新增」的存储过程，可重复执行，补跑不会报 `Duplicate column`。

结构化剂量（V8）：

```
mysql -uroot -p --default-character-set=utf8mb4 medicine -e "source src/main/resources/db/V8__s4_item_dose.sql"
```

- `V8` 给 `prescription_item` 加单次剂量、剂量单位与每日次数；三列可空，历史处方仍按 `dosage` 文本展示，机器预审自动回退到「总量 ÷ 天数」估算；同样可重复执行。

> 排障：处方相关接口若返回 `50000 服务器内部错误`，绝大多数是漏执行 `V7`/`V8`——缺列时 MySQL 会报 `Unknown column`。补跑上面两个脚本即可，无需重启后端或重新登录。

问诊图片保存在后端启动目录下的 `storage/messages/{orderId}/`，已在 `.gitignore` 中忽略，无需额外建表。
# S5 医生评价

患者对已完成问诊提交五星评价（含 7 个可选分类星级、标签、文字、匿名），医生目录展示平均分，并支持按姓名/擅长/科室/医院搜索、职称/在线/医院等级筛选与价格/评分排序：

```
mysql -uroot -p --default-character-set=utf8mb4 medicine -e "source src/main/resources/db/V9__s5_doctor_review.sql"
mysql -uroot -p --default-character-set=utf8mb4 medicine -e "source src/main/resources/db/V10__s5_doctor_search.sql"
```

- 一单一评，由 `doctor_review.order_id` 唯一键兜底；
- 患者提交后默认 `VISIBLE`，管理员可隐藏违规评价，不物理删除；
- 电子处方、评价均以真实订单/用户/医生归属为准，不信任前端传 ID。



# 一键部署

```bash
cd deploy
cp .env.example .env
# 修改 MYSQL_ROOT_PASSWORD / JWT_SECRET
docker compose up --build -d
```

打开 `http://localhost:8088`。详见 [deploy/README.md](deploy/README.md)。
