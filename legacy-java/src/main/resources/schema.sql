-- ============================================================
-- MyRTD 数据模型 (POC 阶段)
-- 目标：H2（PostgreSQL 兼容模式 MODE=PostgreSQL）与生产 PostgreSQL 双兼容。
-- 约定：JSON 字段用 TEXT 存储（应用层序列化），避免 H2/PG 的 JSON 类型差异；
--      迁到生产可将 *_json 列改为 PostgreSQL 的 jsonb。
-- ============================================================

-- 设备
CREATE TABLE IF NOT EXISTS equipment (
    eq_id             VARCHAR(64)  PRIMARY KEY,
    area              VARCHAR(64)  NOT NULL,
    state             VARCHAR(32)  NOT NULL,          -- IDLE/RUN/DOWN/PM/SETUP
    mounted_reticles  TEXT,                            -- JSON 数组: 当前装载光罩
    qual_recipes      TEXT,                            -- JSON 数组: 可跑 recipe (qualification)
    updated_at        TIMESTAMP    NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_equipment_area ON equipment(area);

-- 在制品 / 候选 lot
CREATE TABLE IF NOT EXISTS lot (
    lot_id            VARCHAR(64)  PRIMARY KEY,
    area              VARCHAR(64)  NOT NULL,
    step              VARCHAR(64),
    recipe            VARCHAR(64),
    required_reticle  VARCHAR(64),
    wip_state         VARCHAR(32)  NOT NULL,           -- WAITING/RUNNABLE/HOLD/RUNNING
    q_time_remaining  DOUBLE PRECISION,                -- 剩余 Q-time(分钟); NULL=无约束
    q_time_window     DOUBLE PRECISION,                -- Q-time 窗口(分钟)
    cr                DOUBLE PRECISION,                -- critical ratio
    hot_lot           BOOLEAN      NOT NULL DEFAULT FALSE,
    kitted            BOOLEAN      NOT NULL DEFAULT TRUE,
    fifo_time         TIMESTAMP,                        -- 进站时间(FIFO 兜底键)
    lot_type          VARCHAR(32),                      -- 批次用途: PRODUCTION/ENGINEERING/QUAL/MONITOR
    lot_cat           VARCHAR(32),                      -- 批次类别(产品族): LOGIC/MEMORY/ANALOG/RF
    data_quality      VARCHAR(16)  NOT NULL DEFAULT 'OK', -- OK/STALE/SUSPECT (见 architecture §3.1.1)
    updated_at        TIMESTAMP    NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_lot_area_state ON lot(area, wip_state);

-- 光罩 (reticle)
CREATE TABLE IF NOT EXISTS reticle (
    reticle_id        VARCHAR(64)  PRIMARY KEY,
    status            VARCHAR(32)  NOT NULL,           -- AVAILABLE/IN_QUAL/OCCUPIED
    location          VARCHAR(64),
    updated_at        TIMESTAMP    NOT NULL
);

-- 派工规则 (配置中心)；pipeline 以 JSON 存储, 版本化
CREATE TABLE IF NOT EXISTS rtd_rule (
    id                VARCHAR(128) PRIMARY KEY,
    scope_level       VARCHAR(16)  NOT NULL,           -- global/area/eq_group/eq
    scope_target      VARCHAR(64),
    trigger_type      VARCHAR(32)  NOT NULL,           -- EQUIPMENT_IDLE/LOT_ARRIVAL/TIMER/MANUAL
    pipeline_json     TEXT         NOT NULL,           -- 算子链 JSON
    version           INT          NOT NULL DEFAULT 1,
    enabled           BOOLEAN      NOT NULL DEFAULT TRUE,
    updated_at        TIMESTAMP    NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_rule_scope ON rtd_rule(scope_level, scope_target, enabled);

-- ============================================================
-- WaferView (旧 MES) 演示库：tx13A 选货逻辑接入用的紧凑子集
-- 取自真实 DDL（WV-MMDBD_LS2.ddl）的关键列，加 wv_ 前缀标明为演示表。
-- 真实接入时改为直连 MES 库 LS2WDEV.DEQP/DLOT/DSUBLOT/DEQPG_EQP。
-- ============================================================

-- 设备（DEQP）：含 4 个有序选货规则码 lot_sel_rule1..4
CREATE TABLE IF NOT EXISTS wv_deqp (
    eqp_id            VARCHAR(10)  PRIMARY KEY,
    area              VARCHAR(64)  NOT NULL,
    eqp_property      VARCHAR(10),                     -- 设备属性(CMP/EP/枚葉研磨…)
    fab_id            VARCHAR(10)  NOT NULL DEFAULT '9999',
    state             VARCHAR(16)  NOT NULL DEFAULT 'IDLE',
    mounted_reticles  TEXT,                             -- JSON 数组
    qual_recipes      TEXT,                             -- JSON 数组
    lot_sel_rule1     CHAR(1)      NOT NULL DEFAULT ' ',-- F/P/S/Q/R/E/C/T
    lot_sel_rule2     CHAR(1)      NOT NULL DEFAULT ' ',
    lot_sel_rule3     CHAR(1)      NOT NULL DEFAULT ' ',
    lot_sel_rule4     CHAR(1)      NOT NULL DEFAULT ' '
);

-- 设备组成员（DEQPG_EQP）：eqp 所属设备组
CREATE TABLE IF NOT EXISTS wv_deqpg_eqp (
    eqpg_id           VARCHAR(10)  NOT NULL,
    eqp_id            VARCHAR(10)  NOT NULL
);

-- 批次（DLOT）
CREATE TABLE IF NOT EXISTS wv_dlot (
    lot_id            VARCHAR(9)   PRIMARY KEY,
    lot_cat           CHAR(1)      NOT NULL DEFAULT 'P',-- P=量产 T/C/W=测试/控制/… H=hold-ish
    prod_id           VARCHAR(20),
    req_cmp_dttm      TIMESTAMP,                        -- 要求完工(交期)
    priority          CHAR(1)      NOT NULL DEFAULT '5',-- 越小越优先
    hold_flg          CHAR(1)      NOT NULL DEFAULT 'N',-- Y=被 HOLD 扣留
    fab_id            VARCHAR(10)  NOT NULL DEFAULT '9999'
);

-- 产品×设备禁投（DPROD_EQP_NG）：该产品禁止在该设备上跑
CREATE TABLE IF NOT EXISTS wv_prod_eqp_ng (
    prod_id           VARCHAR(20)  NOT NULL,
    eqp_id            VARCHAR(10)  NOT NULL
);

-- 子批（DSUBLOT）：候选实体；cur_eqp_id 指向当前可派设备/设备组
CREATE TABLE IF NOT EXISTS wv_dsublot (
    sublot_id         VARCHAR(13)  PRIMARY KEY,
    lot_id            VARCHAR(9)   NOT NULL,
    sublot_categori   CHAR(1)      NOT NULL DEFAULT '0',-- '8'=排除
    sublot_stat       CHAR(1)      NOT NULL DEFAULT 'W',-- 'W'=等待
    cur_sublot_waf_cnt INTEGER     NOT NULL DEFAULT 25,
    ope_cmp_dttm      TIMESTAMP,                        -- 工序完成时间(FIFO 用)
    ope_progress      INTEGER      NOT NULL DEFAULT 0,  -- 工序进度(S 码用)
    cur_eqp_id        VARCHAR(10)  NOT NULL,            -- 指向设备或设备组
    cur_ope_id        VARCHAR(8),
    recipe            VARCHAR(64),
    required_reticle  VARCHAR(64),
    q_time_remaining  DOUBLE PRECISION,
    q_time_window     DOUBLE PRECISION,
    cr                DOUBLE PRECISION,
    hot_lot           BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE INDEX IF NOT EXISTS idx_wv_dsublot_eqp ON wv_dsublot(cur_eqp_id, sublot_stat);

-- 决策追溯 (可拔查)
CREATE TABLE IF NOT EXISTS decision_trace (
    decision_id       VARCHAR(64)  PRIMARY KEY,
    eq_id             VARCHAR(64)  NOT NULL,
    rule_id           VARCHAR(128) NOT NULL,
    ts                TIMESTAMP    NOT NULL,
    steps_json        TEXT         NOT NULL,           -- 各算子输入/输出轨迹
    candidates_json   TEXT         NOT NULL,           -- 候选+因子解释+名次
    chosen_lot_id     VARCHAR(64)
);
CREATE INDEX IF NOT EXISTS idx_trace_eq_ts ON decision_trace(eq_id, ts);
