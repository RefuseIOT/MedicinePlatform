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

---

## 数据与领域模型模块（本分支）

本分支是「数据与领域模型」的独立交付，**不依赖任何后端骨架提交**：

- 纯 JDK 21 + Lombok（编译期）+ JUnit 5 / AssertJ，不引入 Spring、MyBatis；
- 领域层：问诊订单、问诊消息、处方、处方明细、流转记录、药品、医生档案、操作日志；
- 单测：`mvn -B test`，75 项；
- 数据库：`src/main/resources/db/V0__s0_sys_user.sql` → `V1` → `V2` → `V4`，空库可独立建 10 张表，说明见 `src/main/resources/db/README.md`；
- 设计文档：`docs/02-design/数据库设计说明书.md`、`docs/02-design/领域模型设计说明书.md`；
- 后端重做时，可在本模块基础上增加 Spring Boot 依赖或改为多模块工程，领域代码无需改动。
