# MyRTD — 半导体实时派工系统（Node-RED 版 · POC）

实时派工引擎，核心抽象为**算子 × 因子**的可配置管道（取候选 LOT LIST / GET_DATA / DERIVE / FILTER / GROUP / SORT / SELECT / ACTION），
**规则由业务人员在浏览器上可视化配置**，决策可拔查、可解释。对标 IBM **SiView Standard RTD**。

> 本版**基于 Node-RED**：规则编辑器与运行时复用 Node-RED，领域能力以**自定义 SiView 式节点**实现
> （而非通用 function 节点），保住领域语义 / 业务校验 / 决策可解释追溯。决策依据见 [`docs/nodered-decision.md`](docs/nodered-decision.md)。
> 旧版 Java/Spring 引擎已归档于 [`legacy-java/`](legacy-java/)（保留对照与回归基准）。

## 🚀 五分钟上手

前置：**Node.js ≥ 22.9**（用到内置 `node:sqlite`，无原生依赖）。本机 Node 25 可直接运行。

```bash
npm install          # 安装 Node-RED 5 + Express（workspaces）
npm run seed         # 建库 data/rtd.sqlite + 灌演示数据
npm run dev          # 同时起 Node-RED(:1880) 与 门户(:8087)
```

- **门户**：<http://localhost:8087/> —— 派工看板 / 规则管理(生命周期) / 设备绑定 / 数据库连接 / 决策追溯。
- **规则编辑器**：<http://localhost:1880/> —— Node-RED，调色板里有 **RTD** 分类的 9 个领域节点（按 SiView 配色）。

单独启动：`npm run node-red` / `npm run portal`。测试：`npm test`。

## 按设备路由（不走 AREA）

派工路由的唯一依据是 **设备↔规则绑定表 `eqp_rule`**（SiView slide 40 模型：Object Key = 设备 ID）：
MES 发 `POST /dispatch/{eqpId}` → 按 `eqpId` 查绑定定位规则 → 执行。
演示中 `SCANNER-03` 与 `SCANNER-04` **同属 PHOTO 区却绑定不同规则**，证明路由只认设备、与 area 无关。

## 试一试

```bash
# 经门户派工（按设备路由 + 落库追溯）
curl -XPOST http://localhost:8087/api/dispatch/SCANNER-03      # → litho-default，推荐 LOT0231
curl -XPOST http://localhost:8087/api/dispatch/SCANNER-04      # → fifo-simple（同区不同规则）

# 经 Node-RED flow（HTTP 入口）
curl -XPOST http://localhost:1880/dispatch/SCANNER-03
```

## 接外部数据库（DB2 / Oracle / PostgreSQL / MySQL / MSSQL）

门户「数据库连接」页新增命名连接（含主机/凭据，存 `data/connections.json`，gitignore）；
Node-RED 拖 **Get Lot Data** 节点 → 下拉选该连接 → 写 SQL（结果含 `lot_id` 列）即从外部库取候选。
SQLite 内置可用；其它驱动需先 `npm i ibm_db`（DB2）/ `oracledb` / `pg` / `mysql2` / `mssql`，未装会有清晰提示。
`:eqp` / `:area` 占位符自动注入当前设备/工序区（按设备路由）。

## 你不需要懂代码就能做的事（门户「规则管理」）

- 新建/编辑规则 → 填 pipeline（JSON）→ **校验**（引用错因子/漏必填会中文逐条提示）→ 填设备**试跑预览**（不落库，含每节点耗时）→ **保存**（版本+1，回到草稿，下次派工即生效）。
- 可视化拖拽编辑 → 跳转 Node-RED 编辑器搭 flow。
- **生命周期**：草稿 → 提交评审 → 发布 → 部署（`rtd_rule.status` 状态机）。
- **设备绑定**：把某台设备指到某条规则（改的就是路由）。

> 可用因子（FILTER/SORT 选）：Q-time紧急度、光罩匹配、关键比CR、换型成本、急单、FIFO等待、瓶颈喂料、WIP上限压力、工序进度、批次优先级、recipe资格、HOLD、产品×设备禁投、批次用途/类别。**新增因子 = 在 `lib/factors/` 加一个文件**，自动出现在能力目录与下拉框，引擎零改动。

## 模块

| 路径 | 说明 |
|------|------|
| `packages/rtd-nodes/` | **`node-red-contrib-rtd`**：自定义节点（`nodes/`）+ 引擎 `lib/`（15 因子注册表 / 8 算子 / 解释器 / 校验器 / 追溯 / 设备路由 / 多库连接）。Node-RED 与门户共用 `lib/`。 |
| `packages/portal/` | Express + Vue 门户：REST(`server.js`) + 生命周期状态机(`lifecycle.js`) + 单文件 Vue 前端(`public/index.html`) |
| `runtime/node-red/` | Node-RED userDir（`settings.js` 经 `nodesDir` 加载 rtd-nodes；`flows.json` 部署产物） |
| `flows/` | 版本化规则 flow JSON（如 `litho-default.flow.json`） |
| `data/` | `schema.sql` + `seed.sql`（SQLite 方言）；`scripts/seed.js` 重建 `rtd.sqlite` |
| `docs/` | **[系统总览](docs/system-overview.md)** · [配置示例集](docs/cookbook.md) · [msg 结构](docs/msg-schema.md) · [规则元模型](docs/rule-model.md) · [Node-RED 决策](docs/nodered-decision.md) · 索引见 [docs/README](docs/README.md) |
| `legacy-java/` | 归档的原 Java/Spring 引擎（对照与回归基准） |

## 数据 (POC)

**SQLite**（Node 内置 `node:sqlite`，零部署、无原生依赖），由 `npm run seed` 重建。表：
`equipment / lot(含 cur_eqp_id) / reticle / rtd_rule(含 status) / eqp_rule(设备↔规则绑定) / decision_trace`。
生产可平滑迁 PostgreSQL（schema 同名）。

## REST 接口（门户 :8087）

| 方法 & 路径 | 说明 |
|------|------|
| `POST /api/dispatch/{eqpId}` | 按设备路由派工 + 落库追溯 |
| `GET /api/catalog` | 能力目录（算子参数 schema + 因子元数据） |
| `GET /api/rules` ｜ `GET /api/rules/{id}` | 列出 / 读取规则 |
| `POST /api/rules/validate` | 仅校验 pipeline（中文错误/提示） |
| `POST /api/rules/{id}` | 保存规则（先校验，version+1，回草稿即生效） |
| `POST /api/rules/{id}/run` | 试跑预览（不落库，含每节点耗时） |
| `POST /api/rules/{id}/status` | 生命周期迁移（ready/release/deploy/revise/withdraw） |
| `GET /api/equipment` ｜ `GET /api/bindings` ｜ `POST /api/bindings` | 设备 / 设备↔规则绑定 |
| `GET /api/connections` ｜ `POST /api/connections` ｜ `POST /api/connections/{name}/test` | 数据库连接：列出 / 新增 / 测试（Get Lot Data 数据源） |
| `GET /api/traces` ｜ `GET /api/traces/{id}` | 决策追溯历史 / 明细 |

Node-RED admin 端点：`GET /rtd/catalog`、`POST /rtd/validate`（供节点编辑面板用）。
