# 业界 RTD 标杆方案综述与对 MyRTD 的设计启示

> 半导体 / 晶圆 / 封测 · 实时派工系统 (Real-Time Dispatching)

---

## ⚠️ 来源说明（重要）

本环境的联网检索（WebSearch / WebFetch）被企业安全策略阻断，**本篇无法附带实时抓取的网页引用**。
内容基于行业既有公认知识整理，并对各条按置信度标注：

- **[公认]** — 行业广泛接受的成熟事实/方法论，跨多来源一致
- **[一般认知]** — 普遍认知但具体细节可能因厂商/版本而异，建议二次核实
- **[需核实]** — 产品内部实现等，凭一般了解给出，落地前应查官方文档

> 若需正式带引用版本：建议在可联网环境用 `deep-research` 重跑，或人工核对
> Applied Materials、INFICON、Siemens、Critical Manufacturing 官方资料，及下方学术文献。

---

## 1. 业界标杆产品与方案

### 1.1 Applied Materials APF / RTD —— 半导体派工事实标准 [一般认知]
- APF（Applied/Automated Production/Precision Framework）是 AMAT 的工厂自动化软件套件，模块通常包括：
  - **APF RTD (Real-Time Dispatcher)** — 实时派工引擎
  - **APF Scheduler** — 预测性排程
  - **APF MCS (Material Control System)** — 物料/AMHS 调度
  - **APF Reporter / RTR** — 报表与分析
- **RTD 设计理念 [一般认知/需核实]**：
  - **规则驱动、可配置、免编码**：工艺/工业工程人员用规则编辑器配置派工逻辑，不改代码。
  - **事件驱动 + 决策点 (decision)**：设备可用时触发，RTD 对候选 lot 评估并返回**排序候选列表**（而非单一硬性指派），保留产线人工判断空间。
  - **属性 + 规则 + 决策树**：把 lot/设备的属性组合成过滤与排序逻辑。
  - 与 Scheduler 协作：Scheduler 给出全局倾向，RTD 在执行点做实时裁决。
- **对 MyRTD 的印证**：我们的 "List/Filter/Sort 算子 + 因子" + "可配置 + 可解释 + 返回 Top-N 候选" 与 APF RTD 的范式高度一致——这是被大规模量产验证的方向。

### 1.2 其他成熟商用方案 [一般认知]
| 方案 | 定位 | 与派工相关点 |
|------|------|------------|
| **Siemens Opcenter (原 Camstar) + Opcenter APS (原 Preactor)** | MES + APS | MES 执行 + 有限产能排程；半导体/电子广泛使用 |
| **INFICON FabGuard / FPS / FabTime** | 良率/产能/cycle-time 分析 | FabTime 系出 cycle time、X-factor、WIP 管理学派 |
| **Critical Manufacturing MES** | 现代化半导体/电子 MES | 内建 dispatching、调度、工业 4.0 架构 |
| **SAP ME / MII** | 通用 MES | 离散制造为主，半导体派工能力较弱 |
| **Brooks / 各厂自研 (FactoryWorks 等)** | MES | 老牌晶圆厂 MES |
- **头部晶圆厂（台积电/三星等）[需核实]**：多有自研或深度定制的派工/调度系统，公开技术细节极少；公开论文多聚焦 cycle time、X-factor 控制、瓶颈调度方法论。

---

## 2. 派工方法论（核心，高置信）

### 2.1 经典单一派工规则 [公认]
| 规则 | 含义 | 优化目标 |
|------|------|---------|
| FIFO | 先到先做 | 公平、可预测 |
| SPT (最短工时) | 工时短的先做 | 降低平均流动时间、WIP |
| EDD (最早交期) | 交期近的先做 | 降低延误 |
| CR (Critical Ratio 关键比) | =剩余时间/剩余工作量，比值小的先做 | 交期达成 |
| LS / MS (最小松弛) | 松弛时间小的先做 | 交期达成 |
| COVERT / ATC | 加权延误成本类规则 | 加权延误最小化 |

### 2.2 加权指数派工 (Weighted Index / Composite Dispatching) [公认]
- 把多个归一化因子线性加权成综合分：`Index = Σ wᵢ·factorᵢ`，按分排序。
- 业界主流，因为单一规则无法同时兼顾交期、产能、换型等多目标。
- **印证 MyRTD**：正是我们 Sort 算子的"加权打分"模式。

### 2.3 X-factor / Flow-factor 派工 [公认]
- X-factor = 实际 cycle time / 理论纯加工时间（理想=1，实际可达 2~5+）。
- 以 X-factor 为目标平滑各站排队，控制 cycle time 稳定性（fluctuation smoothing 思想）。

### 2.4 Q-time（排队时间）约束派工 [公认]
- 工序间存在最大允许等待时间，超时导致**报废/返工**（如某些薄膜/清洗后氧化窗口）。
- Q-time 感知派工：临近 Q-time 死线的 lot 紧急度指数级上升，优先处理。
- **半导体派工不可妥协的硬/软混合约束**，MyRTD 已将其建模为因子 + Filter(硬死线) + Sort(紧急度)。

### 2.5 瓶颈调度 (Bottleneck / Theory of Constraints) [公认]
- Goldratt TOC / Drum-Buffer-Rope：瓶颈站（常为光刻）决定全厂节奏。
- 核心目标：**不让瓶颈饿着**，瓶颈前保留缓冲，非瓶颈服从瓶颈节奏。
- CONWIP / WIP 上限控制配合使用。

### 2.6 批处理凑批 (Batch Formation) [公认]
- 炉管/扩散/部分湿法是批处理设备，一次跑多片。
- 决策：**何时凑够一批开炉 vs 再等更多同类 lot**（greedy 即时开 vs look-ahead 等待）。
- 涉及 recipe 兼容性、最小/最大批量、下游 Q-time。
- **印证 MyRTD**：这正是我们补的 **Group/Batch 算子**——List/Filter/Sort 无法表达，必须独立。

### 2.7 换型/Setup 最小化 [公认]
- 序列相关换型（sequence-dependent setup）：光刻换 reticle、离子注入换 species、刻蚀换 chamber recipe。
- 与交期/Q-time 常冲突，需加权权衡（与当前 setup 一致则 Sort 加分）。

### 2.8 急单 / 热批 (Hot Lot) 处理 [公认]
- 工程片、急单、super-hot 分优先级层；高优先级插队但受 Q-time/能力约束限制。
- 通常作为高权重因子或独立优先级分层。

### 2.9 重入式产线 (Re-entrant) [公认]
- lot 在同一设备区往复访问几十次（光刻最典型），使排程极难。
- 经典应对：fluctuation smoothing 策略（Lu-Kumar 等）、按"层/turn"区分优先级。

---

## 3. RTD 与 MES / APS / 调度的分层关系 [公认]

| 层级 | 时间尺度 | 职责 | 形态 |
|------|---------|------|------|
| Planning (ERP/APS) | 周/天 | 产能、投料计划 | 优化/LP |
| Scheduling | 班次/小时 | 预测性、有限产能排程 | 启发式+优化 |
| **Dispatching (RTD)** | 秒级/事件驱动 | 此刻该做什么 | 规则+实时打分 |
| Execution (MES/EAP) | 实时 | 执行、采集、设备控制 | 事务系统 |

- **关键定位**：RTD 是**反应式、局部、实时**的执行点裁决；Scheduling 是**预测式、全局倾向**。
- 二者互补：Scheduler 给方向，RTD 在真实状态下落地。**RTD 不该去做全局最优排程**。

---

## 4. 架构与工程范式 [公认 / 一般认知]

1. **事件驱动 + 低延迟**：设备 Idle 事件触发，决策需亚秒级；状态驻内存。
2. **规则可配置、免编码**：产线规则高频变更，必须配置化、热更新——成熟产品的共同特征。
3. **决策可解释**：返回排序候选 + 各因子得分明细；黑盒派工产线不接受。
4. **仿真 / What-if 回放**：新规则上线前用历史数据回测 KPI，禁止裸奔。
5. **返回候选而非强制指派 [一般认知]**：多数成熟 RTD 给排序建议，保留人工/自动两种模式。
6. **可维护性**：规则随产线/产品/设备变更频繁演进，规则与引擎解耦是长期可维护的关键。

---

## 5. 成功要素与失败教训 [公认]

**成功要素**
- 规则可解释 + 产线信任：工程师能看懂、能改，才会用。
- 数据质量：设备状态、WIP、Q-time 实时准确——RTD 的地基。
- 聚焦瓶颈：先把瓶颈站派工做好，收益最大。
- 增量上线 + 仿真验证：单工序区试点，回测后推广。

**常见失败教训**
- **追求全局最优的陷阱**：高频变动下算不动、不稳定；"够好且快且可解释"胜过"最优但黑盒"。
- **数据垃圾进垃圾出**：状态不准则再好的算法也失效。
- **黑盒不可解释**：产线不信任 → 弃用或绕过。
- **规则爆炸难维护**：规则缺乏抽象/版本管理 → 失控。
- **忽视 Q-time / 能力约束**：直接报废产品。

---

## 6. 学术界经典方法论 [公认]

- **Panwalkar & Iskander (1977)** — 派工规则大综述（百余条规则分类）。
- **Goldratt — Theory of Constraints / Drum-Buffer-Rope** — 瓶颈管理基石。
- **Wein (1988)** — 半导体重入式产线调度研究。
- **Lu, Ramaswamy & Kumar** — fluctuation smoothing 策略（FSVCT/FSMCT），降低 cycle time 方差。
- **Vepsalainen & Morton — ATC (Apparent Tardiness Cost)** — 加权延误规则。
- **COVERT 规则** — cost over time，延误成本类。
- **近年趋势**：基于机器学习/强化学习的派工（deep RL dispatching）——研究活跃，但工业落地仍以可解释规则为主，ML 多作辅助调参/预测。

---

## 7. 对 MyRTD 的设计启示（校准结论）

| 业界经验 | MyRTD 现状 | 校准动作 |
|---------|-----------|---------|
| 规则驱动 + 免编码 + 可解释（APF RTD 范式） | ✅ 算子×因子 + 可拔查 | 保持；强化决策追溯面板 |
| 返回排序候选而非强制指派 | ✅ Select Top-N + Action(RECOMMEND) | 增加 AUTO/RECOMMEND 双模式 |
| 加权指数 + 多键排序 两种 Sort 模式 | ✅ 已设计两模式 | 保持 |
| Q-time 硬死线 + 紧急度因子 | ✅ 已建模 | 紧急度用指数曲线，临界陡升 |
| 瓶颈优先（TOC） | ⚠️ 有"瓶颈喂料"因子，无系统化瓶颈策略 | 增加瓶颈站专属规则集 + WIP 上限 |
| Batch formation（炉管） | ✅ 已补 Group/Batch 算子 | 落地 look-ahead 凑批策略 |
| 仿真回放验证 | ✅ 可配置 EventStore + 回放 | 试点工序区默认开启 |
| 不追求全局最优 | ✅ 局部实时哲学 | 守住，勿被"最优"诱惑 |
| 数据质量地基 | ⚠️ 未专门设计 | 接入层加数据校验/告警 |
| 分层定位（不做 Scheduling） | ✅ 架构已分层 | 守住边界，与上游 APS 接口清晰 |

**一句话结论**：MyRTD 的核心抽象（算子×因子、可配置、可解释、返回候选、可选回放）与业界成熟 RTD（以 Applied Materials APF/RTD 为代表）的范式是一致的、被验证的方向。下一步重点补三块业界强调但我们尚弱的：**① 系统化瓶颈调度策略；② 接入层数据质量保障；③ look-ahead 凑批**。

---

## 待办：正式引用补全

在可联网环境用 `deep-research` 重跑本主题，对以下重点补官方/学术引用：
- Applied Materials APF/RTD 官方产品文档
- Panwalkar & Iskander (1977)、Lu-Kumar fluctuation smoothing 原始论文
- Q-time constraint dispatching、X-factor dispatching 综述论文
