# 技术决策：采用 Node-RED + 自定义 SiView 式领域节点

> 本篇记录 MyRTD 从「Java 自研引擎」转向「Node-RED」的决策依据与落地方式。
> 姊妹篇：[architecture.md](./architecture.md)（系统架构）、[rule-model.md](./rule-model.md)（规则元模型）。

## 背景

MyRTD 对标 IBM **SiView Standard RTD**（见 `docs/SiView Introduction - RTD.v1.1.pptx`）。SiView RTD 基于 **Node-RED**：
浏览器拖拽连线编辑规则、业务人员自助配置、海量协议节点。MyRTD 初版是 Java 17 + Spring Boot 的自研等价物
（算子 × 因子可配置管道 + 自描述目录 + 校验 + 决策追溯 + 自研流程画布）。

## 决策

**采用 Node-RED 作为规则编辑器与运行时**，但**保留 MyRTD 的核心卖点**——领域语义、业务校验、决策可解释追溯——
做法与 SiView 一致：**自定义 SiView 式领域节点**（而非用通用 function 节点写任意 JS）。

### 为什么不是「纯通用 Node-RED」

Node-RED 的强项是「通用可编程性 + I/O 广度 + 现成编辑器」，不是「派工决策本身」。直接用通用节点会**丢掉** MyRTD 的护栏：
业务语义校验、领域级可解释追溯、受约束的安全配置面。因此：

- **节点 = 算子**：把 LIST/DERIVE/FILTER/GROUP/SORT/SELECT/ACTION 做成 9 个自定义节点（含 mes-in/result），
  按 SiView slide 32 配色（数据源黄 / 处理蓝 / 分组紫 / 输出绿 / 触发灰）。
- **因子 = 共享注册表**：15 个因子在 `packages/rtd-nodes/lib/factors/`，**加一个因子文件即自动注册、自动出现在能力目录**。
- **可解释追溯**：每步 before/after 数 + 每候选逐因子解释 + 被硬过滤剔除的候选及原因，落 `decision_trace`。
- **业务校验**：`/rtd/catalog` 自描述 + 校验器（对照算子参数 schema 与因子目录核对），让「配错的规则配不进去」。

### 取舍（诚实记录）

| 维度 | 自研 Java（旧） | Node-RED + 领域节点（新） |
|---|---|---|
| 编辑器 | 自研流程画布（需自己维护） | Node-RED 成熟编辑器（白嫖：调色板/连线/subflow/导入导出） |
| 连接器生态 | 无 | Node-RED 海量协议节点 |
| 领域可解释/校验 | 强（一等公民） | **保留**（自定义节点 + 共享 lib） |
| 技术栈 | JVM 单栈 | Node.js 单栈 |
| 通用可编程 | 受约束（安全） | 受约束（仍用领域节点，不开放任意 JS） |

净效果：用「自研画布的维护成本」换「Node-RED 成熟编辑器 + 生态」，同时通过自定义节点守住领域护栏。

## 落地结构

- `packages/rtd-nodes/` — `node-red-contrib-rtd`：自定义节点 + `lib/`（因子/算子/解释器/校验器/追溯/路由/多库连接，可单测、被门户共用）。
- `packages/portal/` — Express + Vue 门户：派工看板 / 规则生命周期 / Run Rules / 设备绑定 / 数据库连接 / 追溯。
- `runtime/node-red/` — Node-RED userDir（`nodesDir` 指向 rtd-nodes）。
- `data/` — SQLite（`node:sqlite`，无原生依赖）。
- 旧实现归档于 `legacy-java/`（保留对照与回归基准）。

## 与 SiView 的差距（POC 范围）

- 单 Node-RED 实例 + DB 记录生命周期版本，模拟 SiView 的 dev/prod 分离；未引入 LVS+keepalived 集群（规模化项）。
- RBAC / i18n / Dashboard / Time Travel / WIP Simulator 为后续阶段。
