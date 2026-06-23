# RTD 系统架构设计与技术选型

> ⚠️ **本篇是早期概念架构（Java 版语境）**，记录设计目标/NFR/分层/选型权衡，仍有参考价值。
> **当前实现（Node.js + Node-RED）的权威说明见 [system-overview.md](system-overview.md)。**

> 半导体 / 晶圆 / 封测场景 · 实时派工系统 (Real-Time Dispatching)
> 阶段：概念设计 · 引擎内核：可配置 List / Filter / Sort 管道

---

## 1. 设计目标与非功能需求 (NFR)

| 维度 | 目标 | 说明 |
|------|------|------|
| 决策延迟 | P99 < 300ms / 单设备事件 | 设备 Idle 后必须快速给出派工候选 |
| 吞吐 | ≥ 数千设备 · 数十万 move/天 | 全厂规模需水平扩展 |
| 可用性 | 99.9%+ (7×24) | 派工中断 = 产线停摆，需多实例 + 故障转移 |
| 可配置性 | 规则热更新、产线自助配 | List/Filter/Sort 全表驱动，不重启生效 |
| 可解释性 | 每个决策可下钻追溯 | 输出管道全过程 + 因子明细 |
| 可仿真 | 历史事件回放验证 | 新规则上线前先回测，禁止裸奔上线 |
| 数据一致性 | 单设备派工串行、幂等 | 避免双重派料 |

---

## 2. 总体架构（分层）

```
┌──────────────────────────────────────────────────────────────┐
│  接入层 Integration Layer                                       │
│  MES / EAP / 设备状态 / WIP / Reticle库 / 工艺路线 / Q-time       │
│  适配器: REST / DB-CDC / SECS-GEM(经EAP) / 文件                  │
└───────────────────────────┬──────────────────────────────────┘
                            │ 标准化事件
                            ▼
┌──────────────────────────────────────────────────────────────┐
│  消息传输层 Messaging (抽象, 可插拔后端)                          │
│  topic: eq-state / wip-move / hold-release / reticle / config   │
│  后端: IBM MQ | Kafka | RabbitMQ ... 经统一 MessageBus 接口      │
│  作用: 解耦、削峰、可靠投递                                       │
└──────────────┬───────────────────────────────┬────────────────┘
               ▼                                ▼ (可选, 可配置)
   ┌─────────────────────┐         ┌────────────────────────────┐
   │  实时状态层 State Store │         │ 事件归档 EventStore (可开关) │
   │  内存快照(WIP/EQ/...)  │         │ 按 topic/工序区 配置是否归档  │
   │  内存网格+Redis兜底     │         │ 后端可配: TSDB/CK/文件/无    │
   └──────────┬──────────┘         └──────────────┬─────────────┘
              ▼                                    │ 仅当开启回放时
                                                   ▼
┌──────────────────────────────────────────────────────────────┐
│  决策引擎 Dispatch Engine  ★核心★                               │
│  ┌─────────┐  ┌──────────┐  ┌─────────┐                        │
│  │  LIST   │→ │  FILTER  │→ │  SORT   │ → 有序派工候选            │
│  │ 取候选   │  │硬/软谓词链│  │多键/打分 │                         │
│  └─────────┘  └──────────┘  └─────────┘                        │
│  规则解释器 (Rule Interpreter) · 决策追溯 (Trace)                 │
└──────┬──────────────────────────────────────┬─────────────────┘
       │ 读规则                                 │ 派工指令回写MES/EAP
       ▼                                       ▼
┌────────────────────┐              ┌──────────────────────────┐
│ 配置中心 Rule Store  │              │ 仿真/回放 Simulation (可选)  │
│ DispatchRuleSet      │              │ 离散事件仿真(DES) + 回测     │
│ (PostgreSQL, 版本化) │              │ 数据源=EventStore(开启时)    │
└────────────────────┘              └──────────────────────────┘
       ▲                                       ▲
       └───────────────┬───────────────────────┘
                       ▼
┌──────────────────────────────────────────────────────────────┐
│  API & UI 层                                                    │
│  REST/gRPC API · Vue 派工看板 · 规则配置界面 · 决策追溯面板        │
└──────────────────────────────────────────────────────────────┘
┌──────────────────────────────────────────────────────────────┐
│  可观测性 Observability: 日志 / 指标(Prometheus) / 链路追踪        │
└──────────────────────────────────────────────────────────────┘
```

---

## 3. 各层职责

### 3.1 接入层 (Integration)
- **适配器模式**：每种数据源一个 adapter，把异构数据标准化成内部事件。
- 半导体现场数据通常来自 **MES（WIP/工艺路线/Q-time）** 与 **EAP（设备状态，封装 SECS/GEM）**。RTD 一般不直连设备，经 EAP/MES。
- 优先 **DB-CDC（变更数据捕获）** 或 MES 主动推事件；避免轮询全表。

#### 3.1.1 数据质量保障 (Data Quality Gate) ★业界地基★
> 业界公认教训：**数据垃圾进 = 派工垃圾出**。设备状态/WIP/Q-time 不准，再好的算法都失效。
> 因此在接入层与状态层之间设一道质量闸门，是 RTD 的地基而非可选项。

- **校验维度**：
  - **完整性**：必填字段缺失（lot 无 recipe / 设备无状态）→ 拒绝入快照并告警。
  - **时效性**：事件时间戳滞后超阈值 → 标记为"陈旧状态"，决策时降权或排除。
  - **一致性**：状态机非法跳变（如 RUN→IDLE 无 end 事件）、WIP 位置矛盾 → 告警。
  - **范围**：Q-time/工时为负、数值越界 → 拦截。
- **处理策略**：
  - 硬错误（缺关键字段）→ 拒绝 + 告警，不污染内存快照。
  - 软问题（陈旧/可疑）→ 入快照但打 `dataQuality` 标记，供决策引擎按策略降权/排除。
- **可观测**：数据质量指标（拒绝率、陈旧率、字段缺失 Top-N）纳入监控面板，作为 RTD 健康度的先行指标。
- **决策侧呼应**：候选行携带数据质量标记，Filter 可配置"排除陈旧状态设备/lot"，决策追溯中体现。

### 3.2 消息传输层 (抽象, 可插拔)
- 一切状态变更转为标准事件，经统一 **MessageBus 接口**传输；后端可插拔（IBM MQ / Kafka / RabbitMQ）。
- 引擎只依赖抽象接口，不绑定具体中间件——换后端不改业务代码。
- 保证同设备事件有序（MQ 用顺序队列 / Kafka 用分区键按设备）。
- **传输与归档解耦**：消息传输只负责"实时投递"，是否长期保留交由下游可选的 EventStore 决定（见 3.3.1）。

### 3.3 实时状态层
- 内存快照保证 **百毫秒决策**，不查库。
- **Q-time 倒计时**由状态层维护（定时推进 + 死线告警）。
- 单机起步用本地堆 + Redis 持久化；规模化用 **Hazelcast / Apache Ignite** 做分布式内存网格 + 设备级亲和路由。

### 3.3.1 事件归档 EventStore（可选 · 可配置）
- **不是所有场景都需要回放**，因此事件归档做成**可开关、可插拔的能力**，而非架构刚需。
- **可配置维度**：
  - **开关**：全局或按 topic / 工序区粒度决定是否归档（如只归档光刻区，其他区关闭）。
  - **后端**：`none`（不归档）/ `file` / `TimescaleDB` / `ClickHouse`，经统一 `EventStore` 接口切换。
  - **保留策略**：保留时长、采样率（全量 or 抽样）。
- 关闭归档时，系统照常实时派工，仅"仿真/回放"功能不可用——回放是归档的下游消费方。
- 配置示例见 [§4.1](#41-基础设施可配置项)。

### 3.4 决策引擎（核心）
- **规则解释器**：把 DispatchRuleSet 配置翻译为 List→Filter→Sort 执行。
- **List**：按 scope 取候选 + join 出 Filter/Sort 所需全部字段。
- **Filter**：硬谓词(剔除) + 软谓词(打标分区，如 mask unmatched)。
- **Sort**：多键排序 或 加权打分单键，两种模式可切换。
- **Trace**：记录每行走过管道的全过程，支撑可拔查。
- **并发控制**：同一设备决策串行化（设备级锁/单分区单消费者）+ 派工指令幂等。

### 3.5 配置中心
- `DispatchRuleSet` 版本化存储，支持 **全局→工序区→设备组→设备** 就近覆盖。
- 配置变更经 `config` topic 广播，引擎 **热加载**，无需重启。

### 3.6 仿真 / 回放（可选）
- **依赖 EventStore 开启**（见 3.3.1）：仅在目标工序区启用了事件归档时可用。
- 离散事件仿真从 EventStore 重放历史事件，新规则上线前回测 KPI（OTD、X-factor、换型次数）。
- 建议：**关键/高价值工序区开启回放**用于规则验证，低风险或资源受限场景可关闭。

### 3.7 API & UI
- 内部低延迟调用走 **gRPC**；外部/前端走 **REST**。
- 前端三块：派工看板、规则配置、决策追溯面板。

---

## 4. 技术选型

| 层 | 选型 | 备选 | 理由 |
|----|------|------|------|
| 后端语言 | **Java 17 + Spring Boot** | Go / C#(.NET) | 半导体 MES 生态多 Java/JVM；强类型利于约束维护；招人易 |
| 决策引擎 | **自研规则解释器（表驱动）** | Drools | 派工规则简单且高频变更，重型规则引擎(Drools)过度且难维护；自研可控、可解释 |
| 消息传输 | **IBM MQ**（经 MessageBus 抽象） | Kafka / RabbitMQ | 企业级可靠投递、事务强、现场多已有授权与运维；后端可插拔 |
| 事件归档 | **可配置 · 可关闭** | TimescaleDB / ClickHouse / 文件 / none | 非刚需，按 topic/工序区开关；仅回放功能依赖它 |
| 实时状态 | **Hazelcast / Apache Ignite** | 本地堆+Redis | 分布式内存网格，低延迟、设备亲和、横向扩展 |
| 配置/历史库 | **POC: H2** → **生产: PostgreSQL** | MySQL | POC 用 H2 嵌入式零部署（开 PostgreSQL 兼容模式），schema 平滑迁生产 PostgreSQL；生产强一致、JSONB 存规则 |
| 缓存 | **Redis** | — | 状态兜底持久化、热点查询 |
| API | **gRPC(内部) + REST(外部)** | — | 内部低延迟、外部通用 |
| 前端 | **Vue 3 + TypeScript** | React | 派工看板/配置/追溯；按团队栈选型，工业表格组件成熟 |
| 可观测 | **Prometheus + Grafana + OpenTelemetry** | ELK | 决策延迟/吞吐/规则命中率监控 |
| 部署 | **Kubernetes + Docker** | 虚机 | 多实例高可用、滚动发布；产线网络如隔离可私有化部署 |
| CI/CD | **GitLab CI / GitHub Actions** | — | 规则与代码分离发布 |

### 选型核心权衡
- **不用 Drools**：派工逻辑本质是 List/Filter/Sort，自研解释器更轻、可解释、产线可自助配；Drools 的 Rete 网络对此场景是杀鸡用牛刀且追溯困难。
- **消息传输后端抽象化**：引擎依赖统一 `MessageBus` 接口，IBM MQ / Kafka / RabbitMQ 可换。选 IBM MQ 时复用企业既有资产、可靠投递强；代价是无原生重放——重放能力下沉到可选的 EventStore，二者解耦。
- **回放是可选能力**：传输（MessageBus）只管实时投递；归档（EventStore）+ 回放是可插拔、可按工序区开关的下游能力。不需要回放的场景可完全关闭，零额外成本。
- **内存网格优先于纯 DB**：300ms 决策延迟下，DB 查询不可接受，状态必须驻内存。
- **JVM 生态**：与现有 MES 集成、人才供给、第三方库都更顺。如团队是 .NET 栈，C# 同样可行，保持与现有 MES 技术栈一致更重要。

### 4.1 基础设施可配置项

把消息传输、事件归档、回放都抽象成可配置能力，而非写死的架构：

```jsonc
infrastructure {
  "messageBus": {
    "backend": "ibmmq",          // ibmmq | kafka | rabbitmq
    "ordering": "per-equipment"  // 同设备事件保序
  },
  "eventStore": {
    "enabled": true,             // 总开关; false 时禁用归档与回放
    "backend": "timescaledb",    // timescaledb | clickhouse | file | none
    "scope": [                   // 按工序区/topic 粒度开关与保留策略
      { "area": "PHOTO",   "archive": true,  "retentionDays": 90, "sampling": 1.0 },
      { "area": "ETCH",    "archive": true,  "retentionDays": 30, "sampling": 1.0 },
      { "area": "DEFAULT", "archive": false }   // 其余区不归档
    ]
  },
  "simulation": {
    "enabled": true              // 依赖 eventStore.enabled; 仅对已归档工序区可回放
  }
}
```

- `eventStore.enabled = false` → 系统正常实时派工，仅无回放/仿真。
- `scope` 让你**只为高价值工序区（如光刻）开启归档**，控制存储成本。

---

## 5. 关键数据模型（概览）

```
Equipment   { eq_id, area, state, mounted_reticles[], qual_recipes[] }
Lot/WIP     { lot_id, step, recipe, required_reticle, q_time_due,
              cr, hot_lot, kitted, wip_state, fifo_time }
Reticle     { reticle_id, status(available/in-qual/occupied), location }
DispatchRuleSet {
  scope:   { level: global|area|eq_group|eq, target_id }
  list:    { source, wip_states[], join_fields[] }
  filters: [ { field, op, value, mode: hard|soft, enabled, order } ]
  sorts:   [ { key, direction, order } ]   // 或 weighted-score 模式
}
DecisionTrace { decision_id, eq_id, ts, candidates[], pipeline_steps[], chosen }
```

---

## 6. 演进路线（概念 → MVP → 规模化）

| 阶段 | 范围 | 技术形态 |
|------|------|---------|
| **POC** | 跑通光刻区 List→Filter→Sort→Select + 决策追溯，验证抽象 | Spring Boot 单体 + **H2(内存)** + 内存状态，无需 MQ/Redis |
| **MVP** | 单工序区(如光刻)、单机部署、List/Filter/Sort 多键排序、决策追溯、仿真回放(可选开启) | Spring Boot 单体 + 本地内存 + Redis + H2→PostgreSQL + IBM MQ |
| **试点验证** | 接真实 MES/EAP 数据、配置中心、KPI 看板 | 增加适配器 + 配置热更新 + Grafana |
| **规模化** | 全厂多工序区、加权打分、batch formation、Q-time 全局优化 | 内存网格 + K8s 多实例 + gRPC |
| **智能化(可选)** | 强化学习/优化求解辅助调权重 | 离线训练 + 在线 A/B，始终保留规则兜底与可解释 |

---

## 7. 风险与对策

| 风险 | 对策 |
|------|------|
| 数据质量差(状态/WIP 不实时) | 接入层做数据校验与告警；垃圾进垃圾出是 RTD 头号杀手 |
| 决策黑盒，产线不信任 | 可拔查追溯面板 + 因子明细，从 MVP 就内置 |
| 规则改坏导致产线异常 | 强制仿真回测 + 规则版本化 + 一键回滚 |
| 双重派料 | 设备级串行化 + 派工指令幂等 |
| 全局最优陷阱 | 坚持"局部、实时、可解释"，不追求全局最优排程 |
```
