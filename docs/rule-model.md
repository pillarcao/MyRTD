# RTD 规则元模型 (Rule Meta-Model)

> 半导体 / 晶圆 / 封测场景 · 实时派工系统 (Real-Time Dispatching)
> 本篇是 [architecture.md](./architecture.md) 的姊妹篇：架构讲"系统怎么搭"，本篇讲"规则怎么建模"。

---

## 0. 核心洞察：算子 × 因子 是正交两轴

List / Filter / Sort 只是 RTD 规则的三个**算子**，不是全部。真正的抽象是把"一条 RTD 规则由哪些要素构成"拆成两个正交维度：

```
            因子 Factor (操作数, 可插拔, 开放增长)
            CR | Q-time紧急度 | Mask匹配 | Setup成本 | 瓶颈喂料 | FIFO | 急单 | 凑批率 ...
              │        │           │          │
   算子        ▼        ▼           ▼          ▼
 Operator   ┌──────────────────────────────────────┐
 (动词,      │  Filter / Sort / Group / Derive ...   │  每个算子"消费"因子
  小而固定)   └──────────────────────────────────────┘
```

- **算子 (Operator)** 是动词：对候选集做什么操作。数量少、相对固定。
- **因子 (Factor)** 是名词/操作数：候选的一个可计算属性。数量多、开放、不断增长。
- **关键**：同一个因子能被多个算子复用——"Q-time 紧急度"既能用于 Filter（超时剔除），又能用于 Sort（紧急排前），还能用于打分。

> **扩展定位法则**：新派工诉求，先问"是缺因子还是缺算子"。约 90% 是加一个新因子（引擎零改动），仅约 10% 需要加新算子。

---

## 1. 算子全集 (RTD 规则的关键元素)

一条规则 = **信封 (Envelope) + 管道 (Pipeline)**：

```
规则信封 ┌─ Trigger  触发: 设备Idle / 到料 / 定时 / 手动
        └─ Scope    范围: 绑定到 设备/工序区/产品族/recipe
              │
管道 Pipeline ▼  (有序算子链, 对候选集逐级变换)
  ① Source/List   取候选     —— 从哪取、取哪些 WIP 状态
  ② Derive        计算因子    —— 派生列: 算出 CR / Q-time倒计时 / setup成本
  ③ Filter        过滤       —— 硬(剔除) / 软(打标分区, 如 mask unmatched)
  ④ Group/Batch   分组/凑批   —— 炉管凑批、按产品族/光罩分组 ★半导体必需
  ⑤ Sort/Rank     排序       —— 多键 或 加权打分
  ⑥ Select/Limit  选取       —— Top-1 / Top-N / 凑满批容量
  ⑦ Action        动作       —— 推荐 / 自动派工 / 预留光罩 / 置Hold
```

### 算子说明

| 算子 | 职责 | 备注 |
|------|------|------|
| **Trigger** | 规则何时评估 | 设备 Idle / 到料 / 定时 / 手动；属信封 |
| **Scope** | 规则适用范围 | 设备 / 工序区 / 产品族 / recipe；属信封 |
| **List/Source** | 产生候选集 | 数据范围 + WIP 状态过滤 |
| **Derive** | 计算因子（派生列） | 因子计算与使用解耦 |
| **Filter** | 硬剔除 / 软打标 | 软 Filter 不剔除，只打标分区（如 mask unmatched） |
| **Group/Batch** | 分组与凑批 | **半导体炉管/清洗批处理必需**，List/Filter/Sort 表达不了 |
| **Sort/Rank** | 排序 | 多键排序 或 加权打分单键，两模式可切 |
| **Select/Limit** | 选取数量 | Top-1 / Top-N / 凑满批容量 |
| **Action** | 决策后动作 | 仅推荐 vs 自动派工 vs 预留资源 |

> **最易被忽略的算子是 Group 和 Action**。List/Filter/Sort 只覆盖"单 lot 排序"语义；批处理设备和自动/半自动派工需要 Group 与 Action 才完整。

---

## 2. 因子抽象 (可插拔的"要素")

因子是原子单元，每个因子对外暴露多种能力，供不同算子复用：

```
Factor {
  key:        "q_time_urgency"
  compute(lot, eq, ctx) -> value        // 供 Derive / Sort / 打分 用
  asPredicate(op, threshold) -> bool    // 供 Filter 用
  asGroupKey(lot) -> key                // 供 Group 用 (可选)
  explain(lot) -> string                // 供可拔查追溯
}
```

### 因子分类（半导体）

| 类别 | 因子示例 | 主要被哪些算子用 |
|------|---------|----------------|
| 交期类 | CR、剩余松弛、交付日期 | Sort / Filter |
| 时效类 | Q-time 剩余、Q-time 死线 | Filter(硬) / Sort |
| 能力类 | qualification、recipe 匹配 | Filter(硬) |
| 资源类 | mask 匹配、光罩可用、齐套 | Filter / Sort / Group |
| 换型类 | setup 成本、与当前 recipe 一致 | Sort / 打分 |
| 产能类 | 瓶颈喂料、X-factor、凑批率 | Sort / Group |
| 优先级 | 急单/工程片、手动 pin | Sort / Filter |
| 公平性 | FIFO 等待时长 | Sort(兜底键) |

---

## 3. 统一规则 Schema

```jsonc
RtdRule {
  "id": "litho-default",
  "envelope": {
    "trigger": "EQUIPMENT_IDLE",
    "scope":   { "level": "area", "target": "PHOTO" }
  },
  "pipeline": [
    { "op": "LIST",   "source": "area_wip", "wipStates": ["WAITING","RUNNABLE"] },
    { "op": "DERIVE", "factors": ["cr","q_time_urgency","mask_match","setup_cost"] },
    { "op": "FILTER", "rules": [
        { "factor": "qualification",    "mode": "hard", "op": "==", "value": true },
        { "factor": "reticle_available","mode": "hard", "op": "==", "value": true },
        { "factor": "q_time_urgency",   "mode": "hard", "op": "<",  "value": "DEADLINE" },
        { "factor": "mask_match",       "mode": "soft", "tag": "UNMATCHED" }
    ]},
    { "op": "GROUP",  "by": "none" },          // 光刻非批处理; 炉管这里改 batchBy
    { "op": "SORT",   "keys": [
        { "factor": "mask_match",     "dir": "desc", "order": 1 },
        { "factor": "q_time_urgency", "dir": "desc", "order": 2 },
        { "factor": "hot_lot",        "dir": "desc", "order": 3 },
        { "factor": "cr",             "dir": "asc",  "order": 4 },
        { "factor": "fifo_time",      "dir": "asc",  "order": 5 }
    ]},
    { "op": "SELECT", "mode": "TOP_N", "n": 5 },
    { "op": "ACTION", "type": "RECOMMEND" }
  ]
}
```

### 切换到批处理设备（炉管）

同一引擎、同一套因子，只需改两个算子：

```jsonc
{ "op": "GROUP",  "batchBy": "recipe", "minBatch": 4, "maxBatch": 6 },
{ "op": "SELECT", "mode": "FILL_BATCH" }
```

---

## 4. 这个抽象为什么对

1. **可扩展性定位清晰**：新诉求先问"缺因子还是缺算子"。99% 是加因子（一个类 + 注册），引擎零改动。
2. **算子是稳定内核**：7 个算子覆盖派工全语义，几乎不再增长，引擎可以做得很稳。
3. **因子可复用**：一份 Q-time 计算，Filter / Sort / Group 都能用，不重复实现。
4. **天然可解释**：每个因子带 `explain()`，每个算子记录输入输出，可拔查 = 把管道每级 trace 串起来。
5. **可配置 = 组装算子 + 选因子 + 调参**：产线自助，不碰代码。

---

## 5. 与引擎实现的映射

- **规则解释器**按 pipeline 顺序依次执行算子，候选集在算子间流动（带累积的 trace）。
- **因子注册表 (Factor Registry)**：因子以插件形式注册，引擎按 key 查找调用。
- **算子注册表 (Operator Registry)**：算子同样可注册，新增算子是引擎级扩展（低频）。
- **DecisionTrace**：每级算子的输入候选数、输出候选数、各因子取值与 explain，串成完整决策追溯。

---

## 6. 业界校准增强（源自 industry-benchmark.md）

对标 Applied Materials APF/RTD 等成熟方案后，补强四处。下面给出在"算子×因子"框架内的落地方式——**全部落在已有抽象内，无需新增算子内核**。

### 6.1 系统化瓶颈调度（TOC / Drum-Buffer-Rope）

瓶颈站（常为光刻）决定全厂节奏，需成体系而非单一因子。落地方式：

- **新增因子**：
  - `bottleneck_starving`：下游瓶颈站 WIP 低于缓冲下限 → 喂料该瓶颈的 lot 加分（"别让瓶颈饿着"）。
  - `wip_cap_pressure`：本站/下游 WIP 接近上限 → 抑制投入（CONWIP/WIP 上限）。
  - `layer_priority`：重入式产线按"层/turn"区分优先级（呼应 Lu-Kumar fluctuation smoothing）。
- **瓶颈专属规则集**：用 `scope` 给瓶颈工序区单独一套 RtdRule，调高瓶颈相关因子权重；非瓶颈站规则更简单（服从瓶颈节奏）。

```jsonc
{
  "id": "litho-bottleneck",
  "envelope": { "trigger": "EQUIPMENT_IDLE", "scope": { "level": "area", "target": "PHOTO" } },
  "pipeline": [
    { "op": "LIST",   "source": "area_wip" },
    { "op": "DERIVE", "factors": ["q_time_urgency","cr","setup_cost","bottleneck_starving","wip_cap_pressure","layer_priority"] },
    { "op": "FILTER", "rules": [ /* qual / reticle / q-time 死线 ... */ ] },
    { "op": "SORT", "mode": "weighted", "score": [
        { "factor": "q_time_urgency",     "weight": 40 },
        { "factor": "bottleneck_starving","weight": 25 },
        { "factor": "cr",                 "weight": 15, "invert": true },
        { "factor": "setup_cost",         "weight": 15, "invert": true },
        { "factor": "wip_cap_pressure",   "weight": 5,  "invert": true }
    ]},
    { "op": "SELECT", "mode": "TOP_N", "n": 5 },
    { "op": "ACTION", "type": "RECOMMEND" }
  ]
}
```

### 6.2 look-ahead 凑批（Group/Batch 算子增强）

炉管/扩散的核心决策不是"凑够就开"，而是 **"现在开 vs 再等更多同类 lot"** 的权衡。Group 算子参数化：

```jsonc
{ "op": "GROUP",
  "batchBy": "recipe",          // 按 recipe 兼容性分组
  "minBatch": 4, "maxBatch": 6,
  "lookahead": {
    "enabled": true,
    "horizonMin": 30,           // 预看未来30min内将到达的同类lot
    "waitIfBelowMin": true,     // 不足minBatch时, 在不违反Q-time前提下等待
    "qtimeGuard": true          // 等待不得使任何已在批lot超Q-time死线
  }
}
```

- 决策逻辑：候选不足 `minBatch` 时，若 horizon 内有足量同类 lot 将到达 **且** 等待不触发任何 lot 的 Q-time 死线 → 等待；否则即时开批（greedy 兜底）。
- **Q-time 始终是硬约束的上界**：look-ahead 再优也不能等到报废。

### 6.3 Q-time 紧急度：指数曲线

`q_time_urgency` 因子的计算从线性改为**指数**，临界陡升，确保接近死线的 lot 几乎必然排前：

```
remaining_ratio = q_time_remaining / q_time_window     // 1.0=刚进站, 0=死线
urgency = exp( k * (1 - remaining_ratio) )             // k 可配, 默认~3
// remaining_ratio→0 时 urgency 指数级飙升; 充裕时接近平缓
// 硬 Filter 仍独立把关: remaining<=0 直接剔除(已无法挽救)
```

### 6.4 Action 双模式：RECOMMEND / AUTO

对标业界"返回排序候选、保留人工判断"的范式，Action 支持两种模式 + 按工序区/设备配置：

```jsonc
{ "op": "ACTION",
  "type": "RECOMMEND",          // RECOMMEND=仅给排序建议(人工确认) | AUTO=自动派工
  "auto": {
    "enabled": false,
    "confidenceGuard": true,    // Top-1与Top-2分差过小时降级为RECOMMEND, 交人工
    "reserveResources": true    // 自动模式下预留光罩/物料, 防并发抢占
  }
}
```

- 默认 **RECOMMEND**（建立产线信任的安全起点），验证稳定后按工序区逐步开 **AUTO**。
- AUTO 模式 Top-1/Top-2 分差过小（决策不确定）时自动降级人工，避免低置信自动决策。

### 6.5 校准小结（落点）

| 校准项 | 落点 | 是否动内核 |
|--------|------|-----------|
| 瓶颈调度 | 新增 3 个因子 + 瓶颈专属规则集(scope) | 否（加因子） |
| look-ahead 凑批 | Group 算子参数扩展 | 否（算子参数） |
| Q-time 指数紧急度 | q_time_urgency 因子计算口径 | 否（因子内部） |
| Action 双模式 | Action 算子参数扩展 | 否（算子参数） |

> 全部落在"加因子 / 调算子参数"层面，**印证了算子×因子抽象的扩展法则**：成熟方案的高级能力，不需要改引擎内核就能表达。

```
DecisionTrace {
  decision_id, eq_id, ts, rule_id,
  steps: [ { op, inputCount, outputCount, factorValues{}, notes } ],
  candidates: [ { lot_id, factorValues{}, rank, tags[] } ],
  chosen: lot_id | batch[]
}
```
