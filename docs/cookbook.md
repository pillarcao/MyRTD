# 规则配置示例集（Cookbook）

> 各算子的 JSON 配置、`factor` vs `attr` 用法、比较算子（含 IN/NOT IN）、多步查询+过滤、完整规则范例。
> 规则 = pipeline（算子数组），存 `rtd_rule.pipeline_json`；可在门户「规则管理」编辑，或在 Node-RED 拖节点搭。
> 相关：[rule-model.md](rule-model.md)（元模型）· [msg-schema.md](msg-schema.md)（msg 结构）· [waferview-whatnext.md](waferview-whatnext.md)（真实多步范例）。

## 0. 管道形态与占位符

```
取候选 → [取数据丰富 → 过滤]* → 计算因子 → 排序 → 选取 → 动作
GET_LOT_DATA → (GET_DATA → FILTER)… → DERIVE → SORT → SELECT → ACTION
```
SQL 占位符（自动注入，带字符白名单防注入）：
- `:eqp` 当前设备号、`:area` 当前工序区（来自 ctx）
- `:keys` 当前候选的 lot_id 列表（GET_DATA 批量再查用）

---

## 1. 取候选 LOT LIST（GET_LOT_DATA）

选命名连接 + SQL 查候选（结果须含 `lot_id` 列）。

```jsonc
// 本地主库（SQLite）
{ "op":"GET_LOT_DATA", "conn":"main",
  "sql":"SELECT * FROM lot WHERE cur_eqp_id = :eqp AND wip_state = 'WAITING'" }

// 真实 DB2（命名连接 MMDB），含设备组 UNION
{ "op":"GET_LOT_DATA", "conn":"MMDB",
  "sql":"SELECT s.SUBLOT_ID AS lot_id, d.PRIORITY AS priority, s.OPE_CMP_DTTM AS fifo_time \
         FROM LWDEV.DSUBLOT s JOIN LWDEV.DLOT d ON s.LOT_ID=d.LOT_ID \
         WHERE s.SUBLOT_STAT='W' AND s.CUR_EQP_ID IN (VALUES :eqp UNION SELECT EQPG_ID FROM LWDEV.DEQPG_EQP WHERE EQP_ID=:eqp)" }
```
> 列名建议 `AS lot_id / recipe / priority / fifo_time / q_time_remaining / q_time_window …` 对齐因子取值口径。

## 2. 取数据·丰富候选（GET_DATA：Get Lot / Get Cst / Get EQP）

对**当前候选**批量再查一个源，按候选键(`matchKey`，默认 lot_id) join 结果列(`by`)**合并进候选**。
同一算子三种便捷形态：**Get Lot**(matchKey=lot_id) / **Get Cst**(cst_id) / **Get EQP**(cur_eqp_id)。用于再查 逻辑recipe/qtime/片盒态/设备态等。

```jsonc
{ "op":"GET_DATA", "conn":"MMDB", "by":"lot_id",
  "sql":"SELECT s.SUBLOT_ID AS lot_id, COALESCE(MAX(l.RECIP_ID),'') AS logical_recipe \
         FROM LWDEV.DSUBLOT s LEFT JOIN LWDEV.DRECIP_LOOKUP l ON l.ROUTE_ID=s.CUR_ROUTE_ID \
         WHERE s.SUBLOT_ID IN (:keys) GROUP BY s.SUBLOT_ID",
  "prefix":"" }   // prefix 可选：给合并列名加前缀防覆盖
```
随后用 FILTER 的 `attr` 对 `logical_recipe` 过滤（见 §4）。

**按其它键 join（不止 lot_id）**：用 `matchKey`(候选侧键) + `by`(结果侧列) + `:keys`(候选 matchKey 值集) 查关联表。
排序/过滤的 attr 可能跟片盒(CST)、设备(EQP)有关，就用候选上的对应键去查：

```jsonc
// Get Cst：按候选 cst_id 查片盒表（matchKey=cst_id）
{ "op":"GET_DATA", "conn":"MMDB", "matchKey":"cst_id", "by":"cst_id",
  "sql":"SELECT CAR_ID AS cst_id, CARSTATS AS cassette_status, TRAN_STAT AS carrier_tran FROM LWDEV.DCARRIER WHERE CAR_ID IN (:keys)" }

// Get EQP：按候选 cur_eqp_id 查设备表（matchKey=cur_eqp_id）
{ "op":"GET_DATA", "conn":"MMDB", "matchKey":"cur_eqp_id", "by":"eqp_id",
  "sql":"SELECT EQP_ID AS eqp_id, INHIBIT AS eqp_inhibit, RECIP_ID AS eqp_recipe FROM LWDEV.DEQP_STAT WHERE EQP_ID IN (:keys)" }
```
> Node-RED 调色板里有便捷节点 **Get Cst**（预置 matchKey=cst_id）、**Get EQP**（预置 matchKey=cur_eqp_id），拖来改 SQL 即可。
> 合并进来的列（cassette_status / eqp_inhibit / eqp_recipe…）随后即可被 FILTER 的 `attr` 或 SORT 的 `attr` 使用。

## 3. 计算因子（DERIVE）

为候选预计算因子并缓存（供 FILTER/SORT 复用）。

```jsonc
{ "op":"DERIVE", "factors":["q_time_urgency","priority","fifo_time","mask_match"] }
```

## 4. 过滤（FILTER）——重点：factor vs attr、硬/软、IN/NOT IN

一条规则二选一：`factor`（注册因子，会按因子口径计算）或 `attr`（候选的原始属性列，常用于 GET_DATA 丰富的列）。
**一个 FILTER 内多条规则 = AND**（都满足才保留）。

```jsonc
{ "op":"FILTER", "rules":[
  // 按【因子】硬过滤：recipe 不合格剔除
  { "factor":"recipe_qualified", "op":"==", "value":true, "mode":"hard" },

  // 按【因子】硬过滤：排除被 HOLD
  { "factor":"on_hold", "op":"==", "value":false, "mode":"hard" },

  // 按【候选属性】硬过滤：GET_DATA 丰富的 logical_recipe 非空
  { "attr":"logical_recipe", "op":"!=", "value":"", "mode":"hard" },

  // IN / NOT IN：片盒 TRAN_STAT 不属于 MI/AI（value 用数组或逗号串 "MI,AI"）
  { "attr":"carrier_tran", "op":"NOT IN", "value":["MI","AI"], "mode":"hard" },

  // 数值比较：qtime 剩余 > 0（未超时）
  { "attr":"qtime_remaining_sec", "op":">", "value":0, "mode":"hard" },

  // 仅量产片
  { "factor":"lot_type", "op":"==", "value":"PRODUCTION", "mode":"hard" },

  // 软过滤：不剔除，给不匹配的打标签（交给 SORT 把它们排后）
  { "factor":"mask_match", "op":"==", "value":true, "mode":"soft", "tag":"UNMATCHED" }
]}
```

**比较算子**：`== != < <= > >= IN NOT IN`。
**模式**：`hard`=不满足即剔除（带 `FILTERED:<字段>` 原因进追溯）；`soft`=保留并打 `tag`。
**AND / OR**：顶层多条规则=AND；同字段多值用 `IN/NOT IN`；**跨字段 OR/AND 用规则组 `anyOf`/`allOf`**（可嵌套）：

```jsonc
// 未 HOLD  且  (急单 或 Q-time 很急)
{ "op":"FILTER", "rules":[
  { "allOf":[
      { "factor":"on_hold", "op":"==", "value":false },
      { "anyOf":[
          { "factor":"hot_lot",        "op":"==", "value":true },
          { "factor":"q_time_urgency", "op":">",  "value":10 }
      ]}
  ], "mode":"hard" }
]}
```
`anyOf`=组内任一满足(OR)；`allOf`=都满足(AND)；可任意嵌套。叶子用 factor 或 attr。`mode`/`tag` 写在顶层规则上。
（也可把 OR 写进取候选/取数据的 SQL：`WHERE on_hold='N' AND (hot_lot=1 OR ...)`。）

> `value` 省略时默认 `true`，故 `{"factor":"recipe_qualified","mode":"hard"}` 等价于 `==true`。

## 5. 排序（SORT）——多键 / 加权 / factor 或 attr

```jsonc
// 多键（order 越小越先）；键可用 factor 或 attr
{ "op":"SORT", "mode":"keys", "keys":[
  { "attr":"same_recipe",     "dir":"desc", "order":0 },  // 同 recipe 优先（GET_DATA 算出的列）
  { "factor":"q_time_urgency","dir":"desc", "order":1 },  // 越急越前
  { "factor":"priority",      "dir":"asc",  "order":2 },  // 值越小越前
  { "factor":"fifo_time",     "dir":"desc", "order":3 }   // 等待越久越前（兜底）
]}

// 加权打分（综合分降序）；invert=true 表示越小越优
{ "op":"SORT", "mode":"weighted", "score":[
  { "factor":"q_time_urgency", "weight":3 },
  { "factor":"priority",       "weight":2, "invert":true },
  { "factor":"setup_cost",     "weight":1, "invert":true }
]}
```
> SORT 读 DERIVE 缓存的因子值，故排序键涉及的因子要先在 DERIVE 里算过；`attr` 键直接读候选属性。

## 6. 分组/凑批（GROUP）、选取（SELECT）、动作（ACTION）

```jsonc
{ "op":"GROUP",  "by":"none" }                                  // 非批处理透传
{ "op":"GROUP",  "by":"recipe", "batchBy":"recipe", "minBatch":4, "maxBatch":6 } // 炉管按 recipe 凑批

{ "op":"SELECT", "mode":"TOP_N", "n":5 }                        // 取前 5（单 lot 派工）
{ "op":"SELECT", "mode":"FILL_BATCH" }                          // 凑满一批（配合 GROUP）

{ "op":"ACTION", "type":"RECOMMEND" }                           // 仅推荐（人工确认，安全默认）
{ "op":"ACTION", "type":"AUTO", "auto":{ "confidenceGuard":true } } // 自动派 Top-1
```

---

## 7. 完整规则范例

### 7.1 纯 FIFO（最简）
```json
[ {"op":"GET_LOT_DATA","conn":"main","sql":"SELECT * FROM lot WHERE cur_eqp_id=:eqp AND wip_state='WAITING'"},
  {"op":"DERIVE","factors":["fifo_time"]},
  {"op":"SORT","mode":"keys","keys":[{"factor":"fifo_time","dir":"desc","order":1}]},
  {"op":"SELECT","mode":"TOP_N","n":3},
  {"op":"ACTION","type":"RECOMMEND"} ]
```

### 7.2 光刻（光罩匹配优先 + Q-time）
```json
[ {"op":"GET_LOT_DATA","conn":"main","sql":"SELECT * FROM lot WHERE cur_eqp_id=:eqp AND wip_state IN ('WAITING','RUNNABLE')"},
  {"op":"DERIVE","factors":["q_time_urgency","mask_match"]},
  {"op":"FILTER","rules":[{"factor":"mask_match","mode":"soft","tag":"UNMATCHED"}]},
  {"op":"SORT","mode":"keys","keys":[
     {"factor":"mask_match","dir":"desc","order":1},
     {"factor":"q_time_urgency","dir":"desc","order":2}]},
  {"op":"SELECT","mode":"TOP_N","n":5},
  {"op":"ACTION","type":"RECOMMEND"} ]
```

### 7.3 WaferView 多步（查询+过滤多次）
见 [waferview-whatnext.md](waferview-whatnext.md) 与模板 [`data/templates/waferview-whatnext.json`](../data/templates/waferview-whatnext.json)：
候选(设备组UNION)→ EQP inhibit → sel_flg → recipe存在(+同recipe优先) → qtime → 片盒 → 排序 → 选取。

---

## 8. 可用因子清单

| 因子 key | 含义 | 方向 | 可用算子 |
|---|---|---|---|
| `q_time_urgency` | Q-time 紧急度（指数） | 越大越优 | DERIVE/FILTER/SORT |
| `mask_match` | 光罩匹配(1/0) | 越大越优 | FILTER/SORT/GROUP |
| `cr` | 关键比 Critical Ratio | 越小越优 | FILTER/SORT |
| `setup_cost` | 换型成本 | 越小越优 | SORT |
| `hot_lot` | 急单(1/0) | 越大越优 | FILTER/SORT |
| `fifo_time` | FIFO 等待(分钟) | 越大越优 | SORT |
| `priority` | 批次优先级 | 越小越优 | FILTER/SORT |
| `ope_progress` | 工序进度 | 越大越优 | FILTER/SORT |
| `recipe_qualified` | recipe 资格(1/0) | 越大越优 | FILTER/SORT |
| `on_hold` | 被 HOLD(1/0) | 越小越优 | FILTER/SORT |
| `prod_eqp_inhibited` | 产品×设备禁投(1/0) | 越小越优 | FILTER/SORT |
| `lot_type` | 批次用途(字符串) | 无方向 | FILTER/DERIVE/GROUP |
| `lot_cat` | 批次类别(字符串) | 无方向 | FILTER/DERIVE/GROUP |
| `bottleneck_starving` | 瓶颈喂料度 | 越大越优 | SORT |
| `wip_cap_pressure` | WIP 上限压力 | 越小越优 | SORT |

> **factor vs attr**：能用现成因子(口径统一、可解释)就用 `factor`；对 GET_DATA 临时查来的任意列、或本地表原始列做即席条件，用 `attr` 直接比。
> **新增因子** = 在 `packages/rtd-nodes/lib/factors/` 加一个文件，自动出现在能力目录与下拉框（引擎零改动）。

> 能力目录（算子参数 schema + 因子元数据）随时可查：`GET /api/catalog`（门户）或 `GET /rtd/catalog`（Node-RED）。
