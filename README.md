# MyRTD — 半导体实时派工系统 (POC)

实时派工引擎，核心抽象为**算子 × 因子**的可配置管道（List / Filter / Sort / Group / Select / Action），
决策可拔查、规则可配置。设计文档见 [`docs/`](docs/)。

## JDK 要求与运行（重要）

本项目需要 **JDK 17+**（Spring Boot 3.x）。机器全局可继续用 JDK 1.8，**不必修改全局 `JAVA_HOME`**——
仓库内置 `./mvn17` 包装器，仅在运行本项目时临时选用 17+ 的 JDK，不影响其他项目。

```bash
./mvn17 spring-boot:run     # 启动应用
./mvn17 clean package       # 打包
./mvn17 compile             # 编译
```

- `./mvn17` 通过 `/usr/libexec/java_home` 自动挑选 ≥17 的 JDK，找不到则提示并列出可用 JDK。
- 直接用 `mvn`（全局 JDK 1.8）执行 `compile/package` 会被 maven-enforcer-plugin 拦截并给出清晰提示。
- 启动后访问 **http://localhost:8087/** 查看 Vue 派工看板；REST 接口：`GET /api/dispatch/{设备号}`，如 `/api/dispatch/SCANNER-03`。

### IDE（IntelliJ IDEA）
在 *Project Structure → Project SDK* 中**仅为本项目**选 JDK 17+（项目级设置，不影响其他项目）。

## 数据 (POC)

POC 用 **H2 内存库**（PostgreSQL 兼容模式），启动时自动加载 `schema.sql` + `data.sql`（光刻区演示数据）。
调试可开 H2 控制台：http://localhost:8087/h2-console 。生产切 PostgreSQL（schema 已双兼容）。

## 模块

| 路径 | 说明 |
|------|------|
| `src/main/java/com/myrtd/engine` | 引擎内核：7 算子 + 8 因子 + 规则解释器 + JSON 解析 + 决策追溯 |
| `src/main/java/com/myrtd/infra`  | MessageBus / EventStore 可插拔抽象 + 可配置项 |
| `src/main/java/com/myrtd/app`    | Spring Boot Web 层：JDBC StateView / 规则仓储 / 派工服务 / REST |
| `src/main/java/com/myrtd/demo`   | 纯 Java 端到端 Demo（`LithoDemo` / `JsonRuleDemo`） |
| `docs/`                          | 架构、规则元模型、业界标杆综述 |
