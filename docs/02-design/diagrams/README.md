# 设计图源文件与渲染说明

本目录存放数据与领域模型部分的设计图。`.puml` 是源文件，`.png` 是评审/Word 可直接使用的渲染图。

| 文件 | 图号 | 内容 |
|---|---|---|
| `database-er.puml` / `.png` | 图 2-24 | 10 张表的 ER 图 |
| `domain-class-model.puml` / `.png` | 图 3-1 | 领域模型设计类图（聚合、状态机、端口） |
| `prescription-state.puml` / `.png` | 图 3-2 | 处方 6 状态 / 9 迁移 |
| `order-state.puml` / `.png` | 图 3-3 | 问诊订单 5 状态 |

## 渲染

项目不提交 PlantUML jar，使用任意一个 PlantUML 版本渲染即可：

```bat
java -jar plantuml.jar -tpng -charset UTF-8 database-er.puml
java -jar plantuml.jar -tpng -charset UTF-8 domain-class-model.puml
java -jar plantuml.jar -tpng -charset UTF-8 prescription-state.puml order-state.puml
```

- 类图/ER 图使用 PlantUML 内置的 Smetana 布局（`!pragma layout smetana`），不依赖 Graphviz；
- 中文字体使用 `Microsoft YaHei`；Linux 渲染时改成系统已有中文字体；
- 修改 `.puml` 后必须重新导出 `.png`，保证文档与源码一致。

## 约定

1. 图号与《系统设计规格说明书》v2.0 的表号/图号保持一致（表 2-2、图 2-24、图 3-1～3-3）；
2. 图只画关键字段；完整字段、索引、约束以《数据库设计说明书》为准；
3. 不在这里重复 wzy 的架构图（`architecture-*.puml`）与用例图/鲁棒图，避免同一张图两份源文件。
