# MyRTD 系统总览（Node-RED 版）

> 半导体实时派工系统（Real-Time Dispatching）。本篇是**当前实现**的权威说明文档。
> 配套：[nodered-decision.md](nodered-decision.md)（为何用 Node-RED）· [rule-model.md](rule-model.md)（算子×因子元模型）· [msg-schema.md](msg-schema.md)（消息结构）· [architecture.md](architecture.md)（早期概念架构，部分为 Java 版语境）。

---

## 1. 定位

- 核心抽象：**算子 × 因子** 的可配置管道（`GET_LOT_DATA(取候选) → GET_DATA(丰富) → DERIVE → FILTER → GROUP → SORT → SELECT → ACTION`）。
- 规则**由业务人员在浏览器可视化配置**（Node-RED 编辑器 + 门户），决策**可解释、可追溯**。
- 对标 IBM **SiView Standard RTD**；技术栈 **Node.js + Node-RED**（自定义 SiView 式领域节点）。
- 旧 Java/Spring 实现已归档于 [`legacy-java/`](../legacy-java/)（对照与回归基准）。

## 2. 总体架构

```
┌──────────────────────────────────────────────────────────────┐
│ 门户 Portal (Express + Vue, :8087)                              │
│  派工看板 · 公告BBS · 规则管理(生命周期) · 设备绑定 · 数据库连接 · 追溯 │
└───────────┬──────────────────────────────────┬────────────────┘
            │ 管理 REST /api/*                  │ 生成/打开/重建 flow
            ▼                                  ▼
┌────────────────────────┐     ┌───────────────────────────────┐
│ 引擎 lib (rtd-nodes/lib) │     │ Node-RED (编辑器+运行时, :1880)   │
│ 因子(15)/算子(8)/解释器/  │◀───▶│  规则=flow；自定义 RTD 节点(10)    │
│ 校验/追溯/路由/多库连接    │ 共用 │  admin: /rtd/catalog /validate    │
└────────────┬───────────┘     │       /connections               │
             │                  └──────────────┬────────────────┘
             ▼                                 ▼ 执行/自动写回
┌──────────────────────────────────────────────────────────────┐
│ 数据层 SQLite (node:sqlite, 无原生依赖)                          │
│  equipment / lot / reticle / rtd_rule / eqp_rule / notice /     │
│  decision_trace          外部库连接定义: data/connections.json   │
└──────────────────────────────────────────────────────────────┘
```

**两种派工入口（同一引擎）**：
- **门户** `POST /api/dispatch/:eqpId` → 引擎按 DB 规则执行（落库追溯）。
- **Node-RED flow** `POST /rule/<ruleId>/dispatch/:eqpId` → 同一套算子节点执行。

引擎 `lib/` 被 Node-RED（运行时）与门户（管理/试跑）**共用**，保证两边行为一致。

## 3. 目录结构

```
packages/rtd-nodes/        node-red-contrib-rtd
  lib/                     引擎内核（可单测，门户/NodeRED 共用）
    factors/               15 个因子（每文件一个，自动注册）+ index 注册表
    operators/             8 个算子（纯函数）+ index 注册表
    interpreter.js         规则解释器（async，逐级执行+追溯）
    validator.js           规则校验器（对照自描述目录）
    catalog.js             能力目录（算子参数 schema + 因子元数据）
    db.js / db-registry.js 主库状态视图 / 多库命名连接（SQLite+DB2/Oracle…）
    routing.js             设备↔规则绑定查询（按设备路由）
    flowsync.js            Node-RED→规则 自动写回（flows:started 钩子）
    rule.js / candidate.js / comparisons.js
  nodes/                   10 个 Node-RED 节点（.js 运行时 + .html 编辑面板）
    rtd-mes-in（派工入口）/ rtd-get-lot-data（取候选 LOT LIST）/ rtd-get-data（Get Lot 取数·丰富，含 Get Cst/Get EQP 预置）/ rtd-derive /
    rtd-filter / rtd-group / rtd-sort / rtd-select / rtd-action / rtd-result
    _engine.js             共享引擎单例 + 通用算子节点工厂 + admin 端点 + 写回钩子
packages/portal/
  server.js                管理 REST + 静态托管
  lifecycle.js             规则生命周期状态机
  nodered.js               门户↔Node-RED：生成/打开/重建 flow + 回读
  public/index.html        单文件 Vue 门户
runtime/node-red/          Node-RED userDir（settings.js；flows.json 为运行态，gitignore）
data/                      schema.sql + seed.sql（SQLite）；scripts/seed.js 重建
flows/                     版本化示例 flow JSON
legacy-java/               归档的原 Java/Spring 实现
docs/                      本系列文档
```

## 4. 数据模型（SQLite）

| 表 | 用途 | 关键列 |
|----|------|--------|
| `equipment` | 设备 | eq_id, area, state, mounted_reticles, qual_recipes |
| `lot` | 在制品/候选 | lot_id, **cur_eqp_id**(按设备取候选), recipe, wip_state, q_time_*, cr, priority, lot_type/cat, fifo_time |
| `reticle` | 光罩 | reticle_id, status, location |
| `rtd_rule` | 规则(配置中心) | id, name, **function_code**, pipeline_json, version, **status**, is_template, locked_by, enabled |
| `eqp_rule` | **设备↔规则绑定**(派工路由唯一依据) | eqp_id, function_code, rule_id, effective_time, enabled |
| `notice` | 公告/BBS | id, title, body, published, created_by |
| `decision_trace` | 决策追溯(可拔查) | decision_id, eq_id, rule_id, steps_json, candidates_json, chosen_lot_id |

> 外部数据库连接（DB2/Oracle 等，含密码）不在表里，存 `data/connections.json`（gitignore；示例 `connections.example.json`）。

## 5. 按设备路由（不走 AREA）

派工路由的唯一依据是 **`eqp_rule` 绑定表**（SiView slide 40：Object Key = 设备 ID）：
`POST /dispatch/{eqpId}` → 查 `eqp_rule` 定位规则 → 执行。**路由键是设备 ID，与 area 无关**——
同一工序区的不同设备可绑不同规则（如 `SCANNER-03`→litho-default、`SCANNER-04`→fifo-simple）。

## 6. 派工流程（端到端）

```
请求(eqpId) → 派工入口: 建 msg.ctx + 初始化候选/追溯
            → 取候选(取候选 LOT LIST / GET_LOT_DATA): 填 msg.candidates
            → DERIVE: 逐候选算因子
            → FILTER: 硬过滤(剔除,带原因)/软过滤(打标)
            → GROUP/SORT/SELECT: 分组/排序/截取
            → ACTION/结果: 产出推荐 + 决策追溯 → 落 decision_trace / HTTP 返回
```
消息结构与各字段见 [msg-schema.md](msg-schema.md)；算子/因子语义见 [rule-model.md](rule-model.md)。

## 7. 规则生命周期（SiView slide 10/37）

`Draft(草稿) → ReadyForRelease(待发布) → Released(已发布) → Deployed(已部署)`，状态存 `rtd_rule.status`。
- 门户「规则管理」（SiView「Rules Edit」样式：工具栏 + 列 + 复选 + 行操作）做迁移：提交评审/发布/部署/改/撤回。
- **保存规则** = 先校验 → 版本+1 → 回 Draft → **下次派工即按新规则执行（热加载，引擎实时读库）**。

## 8. Node-RED 集成

- **规则 = flow**：门户「在 Node-RED 编辑此规则」按规则 pipeline 生成专属 flow（http-in → 派工入口 → 算子链 → 结果）。
- **只显示选中的规则**：生成时整体替换，Node-RED 一次只展示当前规则（SiView slide 35「按需编辑器」模型）。
- **打开 vs 重建**：已存在该规则 flow → 直接打开（保留你画布上的改动）；点「重建流程图」(force) → 按规则重置。
- **自动写回**（`flowsync.js`，监听 `flows:started`）：在 Node-RED 改完点 Deploy → 自动把 flow 回读为 pipeline 写回 `rtd_rule`（仅内容变化才 version+1）。日志可见：`已自动同步回规则 / 内容无变化 / 未能重建出算子`。
- 派工入口/结果/http 是**必需脚手架**（建 `msg.ctx`、收口）；编辑的是中间算子链。

## 9. 数据源与 Get Lot Data（多数据库）

- **命名连接**：`main`(内置 SQLite 主库) + 用户在门户「数据库连接」页新增 DB2/Oracle/PostgreSQL/MySQL/MSSQL。
- **Get Lot Data 节点**：下拉选连接 + 写 SQL（结果须含 `lot_id` 列；支持 `:eqp`/`:area` 占位符按设备注入）→ 取候选。
- 驱动**懒加载**：SQLite 开箱即用；其它需 `npm i ibm_db|oracledb|pg|mysql2|mssql`，未装给出安装提示。仅允许单条 SELECT。
- 行标准化：列名转小写、`fifo_time` 文本→epoch ms。
- 「查询预览」：连接页可对任意连接跑 SQL 看前 N 行，便于写 SQL。

## 10. 门户功能与权限

| 页面 | 功能 |
|------|------|
| 派工看板 | 选/输入任意设备触发派工；展示有序候选+逐因子解释+管道流转+剔除原因；顶部公告条 |
| 公告 BBS | 已发布公告所有人可见；管理员可新建/发布/取消发布/删除（SiView slide 54） |
| 规则管理 | SiView「Rules Edit」式列表 + 生命周期 + 编辑/试跑(Run Rules,含节点耗时)/校验/复制/锁 |
| 设备绑定 | 维护 `eqp_rule`（设备指到规则） |
| 数据库连接 | 命名连接 增/删/测试 + 查询预览 |
| 决策追溯 | 历史决策列表 + 明细（步骤/候选/因子解释） |

**RBAC-lite**：右上角角色切换 `管理员 / 普通用户`；普通用户只读公告、无管理操作（演示级，未接真实鉴权）。

## 11. REST API 一览（门户 :8087）

```
能力/校验   GET  /api/catalog                  POST /api/rules/validate
规则        GET  /api/rules                    GET  /api/rules/:id
            POST /api/rules/:id  (保存,校验+版本+1)
            POST /api/rules/:id/status         POST /api/rules/:id/enabled
            POST /api/rules/:id/run  (试跑,不落库)
            POST /api/rules/:id/lock | /unlock | /copy     DELETE /api/rules/:id
派工        POST /api/dispatch/:eqpId  (按设备路由+落库)
NodeRED     POST /api/rules/:id/nodered  (生成/打开,可 force 重建)
            POST /api/rules/:id/sync-from-nodered
设备/绑定   GET  /api/equipment                GET/POST /api/bindings
数据库连接  GET/POST /api/connections          DELETE /api/connections/:name
            POST /api/connections/:name/test | /preview
追溯        GET  /api/traces                   GET /api/traces/:id
公告 BBS    GET  /api/notices                  POST /api/notices
            POST /api/notices/:id/publish | /unpublish   DELETE /api/notices/:id
健康        GET  /api/health
```
Node-RED admin（:1880，供节点编辑面板用）：`GET /rtd/catalog`、`POST /rtd/validate`、`GET /rtd/connections`。

## 12. 运行与脚本

前置：**Node.js ≥ 22.9**（用内置 `node:sqlite`）。
```
npm install            # Node-RED 5 + Express
npm run seed           # 建库（已存在则跳过，保护数据）
npm run seed:force     # 强制重建演示数据（会清现有规则/连接）
npm run dev            # 同启 Node-RED(:1880) + 门户(:8087)
npm test               # 引擎单测（node:test）
```

## 13. 与 SiView 的差距（POC 范围，未做）

单 Node-RED 实例（非 LVS 集群）；Time Travel（历史数据回放）、WIP Simulator、完整 RBAC/鉴权、i18n 文案表为后续阶段。
