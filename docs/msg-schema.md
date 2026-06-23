# 消息结构 msg（Node-RED 流中的数据信封）

> 一次派工请求在 flow 中流动的 `msg` 对象约定。`msg` 是 Node-RED 内置的节点间消息对象（见 SiView slide 45），
> RTD 在其上挂载下列字段。无单独定义文件——字段在节点/引擎代码中赋值，本页是其权威约定。

## 字段总表

| 字段 | 类型 | 谁写 | 谁读 | 说明 |
|------|------|------|------|------|
| `msg.eqpId` | string | 派工入口 | 入口/结果 | 本次派工设备号 |
| `msg.ctx` | object | 派工入口（`buildContext`） | 所有算子 | 决策上下文，见下 |
| `msg.candidates` | Candidate[] | 取候选/各算子 | 各算子/结果 | 候选 lot 列表，逐级丰富/筛减 |
| `msg.filtered` | Candidate[] | FILTER | 结果 | 被硬过滤剔除的候选（带原因标签） |
| `msg.trace` | object | 入口/各算子 | 结果 | 执行追溯：`{decisionId, equipmentId, ts, steps[]}` |
| `msg.payload` | object | 结果节点 | HTTP 响应 | 最终决策摘要（见下） |
| `msg.req`/`msg.res` | object | http in | 入口 | HTTP 请求/响应（取 `:eqpId` 路由参数） |

## msg.ctx（决策上下文）— `lib/index.js` buildContext

```js
{
  equipmentId,   // 设备号
  area,          // 工序区（普通属性，非路由键；由设备记录推导，可空）
  now,           // 决策时刻 epoch ms（全程统一，保证一致性/可回放）
  factors,       // 因子注册表（15 个因子，按 key 查）
  state,         // 主库状态视图（取设备/候选/WIP）
  dbRegistry,    // 多库命名连接（Get Lot Data 用）
}
```
> 一次派工只在**入口建一次** ctx，全程共享——保证同一 `now`/同一状态快照/同一 decisionId（详见 [system-overview.md](system-overview.md) §8、关于"为何入口必需"的设计说明）。

## msg.candidates 元素（Candidate）— `lib/candidate.js`

```js
{
  lotId,           // 候选 lot/sublot 号
  attributes:{},   // LIST/GetLotData 从库取出的原始字段（recipe/q_time_*/priority/fifo_time…）
  factorValues:{}, // DERIVE 计算缓存的因子值（供 FILTER/SORT 复用）
  tags:[],         // 软过滤标签（如 UNMATCHED）/ 硬剔除原因（FILTERED:xxx）
  rank,            // SORT 后名次（从 1 起）
}
```

## msg.trace（追溯）

```js
{
  decisionId,            // 决策唯一 ID（uuid；回放可重现）
  equipmentId, ts,       // 设备 / 决策时刻
  steps: [ { op, inputCount, outputCount, elapsedMs } ]  // 每个算子的输入/输出数与耗时
}
```

## msg.payload（结果节点产出）— `nodes/rtd-result.js`

```js
{
  equipmentId, ruleId,
  recommended,           // 首选候选（含名次/标签/因子解释）或 null
  candidates: [...],     // 有序候选（含逐因子人类可读解释）
  filtered:   [...],     // 被剔除候选 + 原因
  steps:      [...],     // 管道流转
}
```

## 流动示意

```
http in → 派工入口         : 建 msg.ctx；msg.candidates=[]；msg.trace 初始化
        → 取候选/GetLotData : 写 msg.candidates
        → DERIVE            : 给每个候选写 factorValues
        → FILTER            : 筛 msg.candidates；剔除项进 msg.filtered（带 FILTERED:* 标签）
        → SORT/SELECT       : 重排/截取 msg.candidates，写 rank
        → ACTION/结果        : msg.payload = 推荐+追溯 → HTTP 返回
```

> 算子的 `msg.ctx` 缺失会报错 `msg.ctx 缺失：管道首端应为 rtd-mes-in 建立上下文`——
> 说明这包消息还没经「派工入口」装上上下文。
