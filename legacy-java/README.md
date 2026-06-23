# legacy-java — 归档：原 Java/Spring Boot 自研引擎

本目录是 MyRTD **重写为 Node-RED 之前**的 Java 17 + Spring Boot 实现，已归档保留（非删除），便于对照移植与回溯。

- `src/` — 引擎内核（7 算子 × 15 因子 + 自描述目录 + 校验器 + 决策追溯）、Spring Web 层、MES 接入抽象层、纯 Java Demo。
- `pom.xml` / `mvn17` / `.java-version` — 原构建配置（JDK 17+ 包装器）。

> 现行系统是仓库根目录的 **Node.js + Node-RED** 版本（见根 `README.md`）。本目录仅供参考，不参与现行构建/运行。

如需运行旧版（独立于新系统）：

```bash
cd legacy-java
./mvn17 spring-boot:run     # 访问 http://localhost:8087/
```

新版与旧版的语义对照：Node 版 `packages/rtd-nodes/lib` 与本目录 `src/main/java/com/myrtd/engine` 1:1 移植——
算子、15 个因子、校验器、追溯、WaferView MES 适配器逐一对应，可用作回归基准。
