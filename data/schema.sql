-- ============================================================
-- MyRTD 数据模型 (Node-RED 重写版 · SQLite 方言)
-- 由原 src/main/resources/schema.sql 移植：
--   TIMESTAMP→TEXT(ISO8601)  BOOLEAN→INTEGER(0/1)  DOUBLE PRECISION→REAL
-- 关键调整（按设备路由，不走 AREA）：
--   · lot 增 cur_eqp_id（候选所属设备/设备组）→ LIST 默认按本设备取候选
--   · rtd_rule 增 status（生命周期）；规则按 id 复用，不以 area 作 scope
--   · 新增 eqp_rule（设备↔规则绑定）→ 派工路由的唯一依据
-- ============================================================

-- 设备
CREATE TABLE IF NOT EXISTS equipment (
    eq_id             TEXT PRIMARY KEY,
    area              TEXT NOT NULL,
    state             TEXT NOT NULL,              -- IDLE/RUN/DOWN/PM/SETUP
    mounted_reticles  TEXT,                        -- JSON 数组: 当前装载光罩
    qual_recipes      TEXT,                        -- JSON 数组: 可跑 recipe (qualification)
    updated_at        TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_equipment_area ON equipment(area);

-- 在制品 / 候选 lot
CREATE TABLE IF NOT EXISTS lot (
    lot_id            TEXT PRIMARY KEY,
    area              TEXT NOT NULL,               -- 普通属性（可用于 FILTER/where），不再是路由键
    cur_eqp_id        TEXT,                        -- 候选当前可派的设备/设备组（按设备路由取候选）
    step              TEXT,
    recipe            TEXT,
    required_reticle  TEXT,
    wip_state         TEXT NOT NULL,               -- WAITING/RUNNABLE/HOLD/RUNNING
    q_time_remaining  REAL,                        -- 剩余 Q-time(分钟); NULL=无约束
    q_time_window     REAL,                        -- Q-time 窗口(分钟)
    cr                REAL,                        -- critical ratio
    hot_lot           INTEGER NOT NULL DEFAULT 0,
    kitted            INTEGER NOT NULL DEFAULT 1,
    fifo_time         TEXT,                        -- 进站时间(FIFO 兜底键)
    lot_type          TEXT,                        -- PRODUCTION/ENGINEERING/QUAL/MONITOR
    lot_cat           TEXT,                        -- 产品族: LOGIC/MEMORY/ANALOG/RF
    data_quality      TEXT NOT NULL DEFAULT 'OK',  -- OK/STALE/SUSPECT
    updated_at        TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_lot_eqp_state ON lot(cur_eqp_id, wip_state);

-- 光罩 (reticle)
CREATE TABLE IF NOT EXISTS reticle (
    reticle_id        TEXT PRIMARY KEY,
    status            TEXT NOT NULL,               -- AVAILABLE/IN_QUAL/OCCUPIED
    location          TEXT,
    updated_at        TEXT NOT NULL
);

-- 派工规则 (配置中心)；pipeline 以 JSON 存储, 版本化 + 生命周期
CREATE TABLE IF NOT EXISTS rtd_rule (
    id                TEXT PRIMARY KEY,
    name              TEXT,                        -- 展示名
    function_code     TEXT NOT NULL DEFAULT 'WhatNextLotList', -- 功能码(SiView 风：WhatNextLotList/WhereNext...)
    trigger_type      TEXT NOT NULL DEFAULT 'EQUIPMENT_IDLE', -- EQUIPMENT_IDLE/LOT_ARRIVAL/TIMER/MANUAL
    pipeline_json     TEXT NOT NULL,               -- 算子链 JSON
    version           INTEGER NOT NULL DEFAULT 1,
    status            TEXT NOT NULL DEFAULT 'DRAFT', -- DRAFT/READY_FOR_RELEASE/RELEASED/DEPLOYED
    is_template       INTEGER NOT NULL DEFAULT 0,   -- 是否模板(SiView Template 列)
    locked_by         TEXT,                         -- 编辑锁定者(SiView Locked by；NULL=未锁)
    enabled           INTEGER NOT NULL DEFAULT 1,
    updated_at        TEXT NOT NULL
);

-- 设备↔规则绑定（SiView slide 40）：派工路由的唯一依据，按 eqp_id 查
CREATE TABLE IF NOT EXISTS eqp_rule (
    eqp_id            TEXT NOT NULL,
    function_code     TEXT NOT NULL DEFAULT 'WHAT_NEXT', -- WHAT_NEXT/WHERE_NEXT...
    rule_id           TEXT NOT NULL,
    effective_time    TEXT NOT NULL,
    enabled           INTEGER NOT NULL DEFAULT 1,
    PRIMARY KEY (eqp_id, function_code, effective_time)
);
CREATE INDEX IF NOT EXISTS idx_eqp_rule_lookup ON eqp_rule(eqp_id, function_code, enabled);

-- 公告 / BBS（SiView slide 54：管理员创建通知并发布到门户看板）
CREATE TABLE IF NOT EXISTS notice (
    id            INTEGER PRIMARY KEY AUTOINCREMENT,
    title         TEXT NOT NULL,
    body          TEXT,
    published     INTEGER NOT NULL DEFAULT 0,   -- 0=草稿 1=已发布
    created_by    TEXT,
    created_at    TEXT NOT NULL,
    updated_at    TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_notice_pub ON notice(published, updated_at);

-- 决策追溯 (可拔查)
CREATE TABLE IF NOT EXISTS decision_trace (
    decision_id       TEXT PRIMARY KEY,
    eq_id             TEXT NOT NULL,
    rule_id           TEXT NOT NULL,
    ts                TEXT NOT NULL,
    steps_json        TEXT NOT NULL,
    candidates_json   TEXT NOT NULL,
    chosen_lot_id     TEXT
);
CREATE INDEX IF NOT EXISTS idx_trace_eq_ts ON decision_trace(eq_id, ts);
