# MyRTD — 半导体实时派工系统 (POC)

实时派工引擎，核心抽象为**算子 × 因子**的可配置管道（List / Filter / Sort / Group / Select / Action），
决策可拔查、**规则由业务人员在网页上可视化配置**。设计文档见 [`docs/`](docs/)。

> POC 主线：把**框架底座**做扎实 + 让**规则交给业务人员自助配置**——不写死具体派工规则。
> 现已打通：自描述能力目录 → 规则校验 → 试跑预览 → 保存即生效（热加载）→ 可视化配置界面 + 决策追溯。

## 🚀 五分钟上手（小白版）

1. **启动**：在项目根目录执行 `./mvn17 spring-boot:run`（首次会下载依赖，稍等）。看到 `Started MyRtdApplication` 即成功。
2. **打开浏览器**访问 **http://localhost:8087/** ，页面顶部有两个标签页：

   **① 派工看板**
   - 输入设备号（默认 `SCANNER-03`）→ 点「触发派工」。
   - 表格按名次给出推荐派工的 lot；点每行「展开 ▼」看**该候选每个因子的取值与解释**（决策为什么这么排，一目了然）。
   - 底部「管道执行轨迹」显示候选数如何在 List→Filter→Sort… 各步被筛减。

   **② 规则配置**（业务人员自助配规则，全程不碰代码/JSON）
   - 左侧是规则列表，点「＋ 新建规则」或点已有规则进入编辑。
   - 填规则信息：作用层级（如 `area`）、作用目标（如 `PHOTO`）、触发方式、是否启用。
   - **搭管道**：点「＋ 添加步骤」，每步先选算子（取候选 LIST / 计算因子 DERIVE / 过滤 FILTER / 分组 GROUP / 排序 SORT / 选取 SELECT / 动作 ACTION），
     选完算子后**下方表单会自动出现该算子需要填的参数**（因子从下拉框选、枚举值给选项），按需填写；可上下移动/删除步骤。
   - 点「**校验**」：配错了（引用了不存在的因子、漏填必填项、枚举值非法等）会用中文逐条告诉你哪一步错了。
   - 填个设备号点「**试跑预览**」：**不保存**就能看到这条规则跑出来的派工结果和完整追溯，确认效果。
   - 点「**保存（即生效）**」：保存成功后版本号 +1，**下一次派工立即按新规则执行，无需重启**。

> 想停止应用：在运行的终端按 `Ctrl+C`。

## 你不需要懂代码就能做的事
- 调整派工优先级 → 在「排序 SORT」步里增删排序键 / 改加权打分权重。
- 加一道硬性门槛（如超 Q-time 死线剔除、排除工程片 `lot_type != ENGINEERING`）→ 在「过滤 FILTER」步里加一条 `hard` 规则。
- 限定取数范围 → 在「取候选 LIST」步里：
  - **结构化条件**（推荐）：加 `where` 条件（选列 + 比较 + 值），如 `lot_type = PRODUCTION`、`lot_cat IN [LOGIC,MEMORY]`；后端自动拼成**参数化** SQL，安全防注入。
  - **原生 SQL**（高级，给工程师）：直接写一段 `SELECT … WHERE area = :area …`（仅允许单条 SELECT，`:area` 自动绑定当前工序区）。
- 试不同策略 → 先「试跑预览」对比效果，满意再「保存」。配坏了不怕：每次保存都是新版本。

> 可用因子（FILTER/SORT 下拉框里选）：Q-time紧急度、光罩匹配、关键比CR、换型成本、急单、FIFO等待、瓶颈喂料、WIP上限压力、**批次用途(lot_type)**、**批次类别(lot_cat)**。新增因子注册后会自动出现在下拉框，引擎零改动。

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
- 启动后访问 **http://localhost:8087/** 查看 Vue 看板 + 规则配置界面。

### REST 接口

| 方法 & 路径 | 说明 |
|------|------|
| `GET /api/dispatch/{设备号}` | 触发一次派工，返回排序候选 + 决策追溯（如 `/api/dispatch/SCANNER-03`） |
| `GET /api/catalog` | **能力目录**：全部算子（含参数 schema）与因子（含元数据）；配置界面/校验器的数据源 |
| `GET /api/rules` ｜ `GET /api/rules/{id}` | 列出 / 读取规则 |
| `POST /api/rules/validate` | 仅校验 pipeline（不落库），返回中文错误/提示 |
| `POST /api/rules/preview` | 试跑预览（不落库），返回决策追溯 |
| `POST /api/rules` | 保存规则（先校验），版本 +1，保存即生效（热加载） |
| `POST /api/rules/{id}/enabled` | 启用 / 停用 |

### IDE（IntelliJ IDEA）
在 *Project Structure → Project SDK* 中**仅为本项目**选 JDK 17+（项目级设置，不影响其他项目）。

## 数据 (POC)

POC 用 **H2 内存库**（PostgreSQL 兼容模式），启动时自动加载 `schema.sql` + `data.sql`（光刻区演示数据）。
调试可开 H2 控制台：http://localhost:8087/h2-console 。生产切 PostgreSQL（schema 已双兼容）。

## 模块

| 路径 | 说明 |
|------|------|
| `src/main/java/com/myrtd/engine` | 引擎内核：7 算子 + 8 因子 + 规则解释器 + JSON 解析 + 决策追溯；**自描述元数据**（`FactorMeta`/`OperatorMeta`/`ParamSpec`）+ **规则校验器**（`RuleValidator`） |
| `src/main/java/com/myrtd/infra`  | MessageBus / EventStore 可插拔抽象 + 可配置项 |
| `src/main/java/com/myrtd/app`    | Spring Boot Web 层：JDBC StateView / 规则仓储 / 派工服务 / **能力目录**（`CatalogController`）/ **规则配置中心**（`RuleAdminService`+`RuleAdminController`）/ REST |
| `src/main/resources/static`      | 单文件 Vue 3 前端：派工看板 + **目录驱动的规则配置界面** + 决策追溯面板 |
| `src/main/java/com/myrtd/demo`   | 纯 Java 端到端 Demo（`LithoDemo` / `JsonRuleDemo`） |
| `docs/`                          | 架构、规则元模型、业界标杆综述 |

## 为什么"业务能自助配规则"

规则不写死在代码里，而是一条 **List→Filter→Sort…** 管道配置（存 `rtd_rule` 表的 JSON）。引擎对外**自描述**有哪些算子/因子（`/api/catalog`），配置界面据此**动态生成表单**，保存前**校验**挡掉错误配置，**试跑**确认效果，保存后**热加载**立即生效。新增派工诉求 ~90% 只是注册一个新因子（引擎零改动，见 [`docs/rule-model.md`](docs/rule-model.md) §0 扩展法则），它会**自动出现在配置界面的因子下拉框里**。
