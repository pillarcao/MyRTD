'use strict';
// MyRTD 门户后端：派工/试跑/目录/校验/规则生命周期/设备绑定/MES 接入 REST + 静态托管。
// 与 Node-RED 共用同一 SQLite 库和同一引擎 lib（rtd-nodes）。

const path = require('node:path');
const express = require('express');
const { createEngine, parseRule } = require('node-red-contrib-rtd');
const lifecycle = require('./lifecycle');
const nodered = require('./nodered');

const PORT = process.env.PORTAL_PORT || 8087;
const engine = createEngine(process.env.RTD_DB_PATH);
const db = engine.state.raw();

// 非破坏迁移：为旧库补齐 SiView 风新列（不重 seed，保留已有规则）
(function ensureColumns() {
  const cols = db.prepare('PRAGMA table_info(rtd_rule)').all().map((c) => c.name);
  const add = (name, ddl) => { if (!cols.includes(name)) db.exec('ALTER TABLE rtd_rule ADD COLUMN ' + ddl); };
  add('function_code', "function_code TEXT NOT NULL DEFAULT 'WhatNextLotList'");
  add('is_template', 'is_template INTEGER NOT NULL DEFAULT 0');
  add('locked_by', 'locked_by TEXT');
})();

// 生命周期状态 → SiView 风显示
const SIVIEW_STATUS = { DRAFT: 'Saved', READY_FOR_RELEASE: 'Ready', RELEASED: 'Released', DEPLOYED: 'Deployed' };

// 公告表迁移（旧库补建，不重 seed）
db.exec(`CREATE TABLE IF NOT EXISTS notice (
  id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, body TEXT,
  published INTEGER NOT NULL DEFAULT 0, created_by TEXT, created_at TEXT NOT NULL, updated_at TEXT NOT NULL)`);

const app = express();
app.use(express.json({ limit: '2mb' }));
app.use(express.static(path.join(__dirname, 'public')));

const ok = (res, data) => res.json(data);
const fail = (res, code, e) => res.status(code).json({ error: String(e.message || e) });

// ---- 能力目录 / 校验 ----
app.get('/api/catalog', (req, res) => { try { ok(res, engine.catalog()); } catch (e) { fail(res, 500, e); } });
app.post('/api/rules/validate', (req, res) => {
  try { ok(res, engine.validate(req.body && req.body.pipeline)); } catch (e) { fail(res, 400, e); }
});

// ---- 规则 CRUD + 生命周期 ----
app.get('/api/rules', (req, res) => {
  try {
    const rows = db.prepare('SELECT id,name,function_code,trigger_type,version,status,is_template,locked_by,enabled,updated_at FROM rtd_rule ORDER BY id').all();
    ok(res, rows.map((r) => ({
      ...r,
      type: 'Flow',
      statusLabel: lifecycle.LABEL[r.status] || r.status,
      siviewStatus: SIVIEW_STATUS[r.status] || r.status,
      isTemplate: !!r.is_template,
      enabled: !!r.enabled,
    })));
  } catch (e) { fail(res, 500, e); }
});

// 锁定/解锁（SiView Locked by / Unlock）
app.post('/api/rules/:id/lock', (req, res) => {
  try {
    db.prepare('UPDATE rtd_rule SET locked_by=?, updated_at=? WHERE id=?')
      .run((req.body || {}).by || 'admin', lifecycle.nowIso(), req.params.id);
    ok(res, { id: req.params.id });
  } catch (e) { fail(res, 400, e); }
});
app.post('/api/rules/:id/unlock', (req, res) => {
  try { db.prepare('UPDATE rtd_rule SET locked_by=NULL WHERE id=?').run(req.params.id); ok(res, { id: req.params.id }); }
  catch (e) { fail(res, 400, e); }
});

// 复制为新规则（SiView 复制图标）
app.post('/api/rules/:id/copy', (req, res) => {
  try {
    const src = db.prepare('SELECT * FROM rtd_rule WHERE id=?').get(req.params.id);
    if (!src) return fail(res, 404, '规则不存在');
    let base = (req.body || {}).newId || (req.params.id + '.Copy');
    let id = base; let i = 1;
    while (db.prepare('SELECT 1 FROM rtd_rule WHERE id=?').get(id)) id = base + '-' + (i++);
    db.prepare('INSERT INTO rtd_rule (id,name,function_code,trigger_type,pipeline_json,version,status,is_template,locked_by,enabled,updated_at) VALUES (?,?,?,?,?,?,?,?,?,?,?)')
      .run(id, id, src.function_code, src.trigger_type, src.pipeline_json, 1, 'DRAFT', 0, null, 1, lifecycle.nowIso());
    ok(res, { id });
  } catch (e) { fail(res, 400, e); }
});

// 删除规则（连带清理其设备绑定）
app.delete('/api/rules/:id', (req, res) => {
  try {
    db.prepare('DELETE FROM eqp_rule WHERE rule_id=?').run(req.params.id);
    db.prepare('DELETE FROM rtd_rule WHERE id=?').run(req.params.id);
    ok(res, { id: req.params.id });
  } catch (e) { fail(res, 400, e); }
});

app.get('/api/rules/:id', (req, res) => {
  try {
    const row = db.prepare('SELECT * FROM rtd_rule WHERE id = ?').get(req.params.id);
    if (!row) return fail(res, 404, '规则不存在');
    ok(res, { ...row, enabled: !!row.enabled, pipeline: JSON.parse(row.pipeline_json) });
  } catch (e) { fail(res, 500, e); }
});

// 保存规则（先校验）→ 回到 DRAFT、version+1、保存即生效（热加载下次派工读新版）
app.post('/api/rules/:id', (req, res) => {
  try {
    const { name, trigger_type, pipeline } = req.body || {};
    const v = engine.validate(pipeline);
    if (!v.valid) return res.status(422).json({ error: '校验未通过', validation: v });
    const id = req.params.id;
    const existing = db.prepare('SELECT version FROM rtd_rule WHERE id = ?').get(id);
    const pj = JSON.stringify(pipeline);
    if (existing) {
      db.prepare('UPDATE rtd_rule SET name=?, trigger_type=?, pipeline_json=?, version=version+1, status=?, updated_at=? WHERE id=?')
        .run(name || id, trigger_type || 'EQUIPMENT_IDLE', pj, 'DRAFT', lifecycle.nowIso(), id);
    } else {
      db.prepare('INSERT INTO rtd_rule (id,name,trigger_type,pipeline_json,version,status,enabled,updated_at) VALUES (?,?,?,?,?,?,?,?)')
        .run(id, name || id, trigger_type || 'EQUIPMENT_IDLE', pj, 1, 'DRAFT', 1, lifecycle.nowIso());
    }
    const row = db.prepare('SELECT version,status FROM rtd_rule WHERE id = ?').get(id);
    ok(res, { id, version: row.version, status: row.status, validation: v });
  } catch (e) { fail(res, 400, e); }
});

app.post('/api/rules/:id/status', (req, res) => {
  try { ok(res, lifecycle.transition(db, req.params.id, (req.body || {}).action)); } catch (e) { fail(res, 409, e); }
});

app.post('/api/rules/:id/enabled', (req, res) => {
  try {
    db.prepare('UPDATE rtd_rule SET enabled=?, updated_at=? WHERE id=?')
      .run((req.body || {}).enabled ? 1 : 0, lifecycle.nowIso(), req.params.id);
    ok(res, { id: req.params.id });
  } catch (e) { fail(res, 400, e); }
});

// 试跑预览（不落库）：在指定设备上跑某条规则，含每步耗时与追溯
app.post('/api/rules/:id/run', async (req, res) => {
  try {
    const eqpId = (req.body || {}).eqpId;
    if (!eqpId) return fail(res, 400, '缺少 eqpId');
    const d = await engine.runRule(req.params.id, eqpId, { now: (req.body || {}).now });
    ok(res, d.trace);
  } catch (e) { fail(res, 400, e); }
});

// ---- 门户规则 ↔ Node-RED flow 打通 ----
// 为该规则在 Node-RED 生成/更新专属 flow（tab）并返回可直接打开该 tab 的深链。
// 可传 body.pipeline 用当前编辑内容生成；否则读库中已存 pipeline。
app.post('/api/rules/:id/nodered', async (req, res) => {
  try {
    let pipeline = (req.body || {}).pipeline;
    if (!pipeline) {
      const row = db.prepare('SELECT pipeline_json FROM rtd_rule WHERE id = ?').get(req.params.id);
      if (!row) return fail(res, 404, '规则不存在');
      pipeline = JSON.parse(row.pipeline_json);
    }
    ok(res, await nodered.deployRuleFlow(req.params.id, pipeline, { force: !!(req.body || {}).force }));
  } catch (e) { fail(res, 502, e); }
});

// 从 Node-RED 回读该规则可视化编辑后的 flow → pipeline，校验后存回 rtd_rule（version+1，回草稿）。
app.post('/api/rules/:id/sync-from-nodered', async (req, res) => {
  try {
    const pipeline = await nodered.readRuleFlow(req.params.id);
    if (!pipeline || pipeline.length === 0) return fail(res, 404, 'Node-RED 中未找到该规则 flow（请先「在 Node-RED 编辑」生成）');
    const v = engine.validate(pipeline);
    db.prepare('UPDATE rtd_rule SET pipeline_json=?, version=version+1, status=?, updated_at=? WHERE id=?')
      .run(JSON.stringify(pipeline), 'DRAFT', lifecycle.nowIso(), req.params.id);
    ok(res, { pipeline, validation: v });
  } catch (e) { fail(res, 502, e); }
});

// ---- 派工（按设备路由，落库）----
app.post('/api/dispatch/:eqpId', async (req, res) => {
  try {
    const d = await engine.dispatch(req.params.eqpId, { now: (req.body || {}).now });
    engine.persistTrace(d);
    ok(res, { ...d.trace, recommended: d.trace.candidates[0] || null });
  } catch (e) { fail(res, 400, e); }
});

// ---- 设备 + 设备↔规则绑定 ----
app.get('/api/equipment', (req, res) => {
  try {
    // equipment 表 ∪ eqp_rule 绑定的设备（后者含 QA_01/$BV_00 等只在 DB2/绑定里出现的真实设备）
    const map = new Map();
    for (const r of db.prepare('SELECT eq_id,area,state FROM equipment').all()) {
      map.set(r.eq_id, { eq_id: r.eq_id, area: r.area, state: r.state });
    }
    for (const b of db.prepare("SELECT DISTINCT eqp_id FROM eqp_rule WHERE enabled=1 AND function_code='WHAT_NEXT'").all()) {
      if (!map.has(b.eqp_id)) map.set(b.eqp_id, { eq_id: b.eqp_id, area: null, state: null });
    }
    const ruleOf = db.prepare("SELECT rule_id FROM eqp_rule WHERE eqp_id=? AND function_code='WHAT_NEXT' AND enabled=1 ORDER BY effective_time DESC LIMIT 1");
    const out = [...map.values()].sort((a, b) => a.eq_id.localeCompare(b.eq_id))
      .map((e) => ({ ...e, ruleId: (ruleOf.get(e.eq_id) || {}).rule_id || null }));
    ok(res, out);
  } catch (e) { fail(res, 500, e); }
});

app.get('/api/bindings', (req, res) => {
  try { ok(res, db.prepare('SELECT * FROM eqp_rule ORDER BY eqp_id, effective_time DESC').all().map((b) => ({ ...b, enabled: !!b.enabled }))); }
  catch (e) { fail(res, 500, e); }
});

app.post('/api/bindings', (req, res) => {
  try {
    const { eqp_id, rule_id, function_code, effective_time } = req.body || {};
    if (!eqp_id || !rule_id) return fail(res, 400, '缺少 eqp_id / rule_id');
    db.prepare('INSERT OR REPLACE INTO eqp_rule (eqp_id,function_code,rule_id,effective_time,enabled) VALUES (?,?,?,?,1)')
      .run(eqp_id, function_code || 'WHAT_NEXT', rule_id, effective_time || lifecycle.nowIso());
    ok(res, { eqp_id, rule_id });
  } catch (e) { fail(res, 400, e); }
});

// ---- 数据库连接管理（Get Lot Data 可选的命名连接：SQLite/DB2/Oracle/PostgreSQL/MySQL/MSSQL） ----
app.get('/api/connections', (req, res) => {
  try { engine.reloadConnections(); ok(res, engine.connections()); } catch (e) { fail(res, 500, e); }
});
app.post('/api/connections', (req, res) => {
  try {
    const b = req.body || {};
    if (!b.name || !b.driver) return fail(res, 400, '缺少 name / driver');
    const desc = { driver: b.driver };
    if (b.driver === 'sqlite') { desc.file = b.file || ''; }
    else { ['host', 'port', 'database', 'user', 'password', 'schema'].forEach((k) => { if (b[k] != null && b[k] !== '') desc[k] = b[k]; }); }
    engine.saveConnection(b.name, desc);
    ok(res, { name: b.name });
  } catch (e) { fail(res, 400, e); }
});
app.delete('/api/connections/:name', (req, res) => {
  try { engine.removeConnection(req.params.name); ok(res, { name: req.params.name }); } catch (e) { fail(res, 400, e); }
});
app.post('/api/connections/:name/test', async (req, res) => {
  try { ok(res, await engine.testConnection(req.params.name)); } catch (e) { fail(res, 400, e); }
});
// 查询预览：对某连接跑 SQL，返回前 N 行（便于编写 Get Lot Data 的 SQL）。
// 可传 eqp/area 绑定 :eqp / :area 占位符（带字符白名单防注入）。
app.post('/api/connections/:name/preview', async (req, res) => {
  try {
    const b = req.body || {};
    if (!b.sql) return fail(res, 400, '缺少 sql');
    const limit = Math.min(Math.max(parseInt(b.limit, 10) || 20, 1), 200);
    let sql = String(b.sql);
    const sub = (ph, v) => {
      if (!sql.includes(ph)) return;
      if (v == null || v === '') throw new Error(`SQL 含 ${ph}，请填“示例设备/区”`);
      if (!/^[A-Za-z0-9._$#-]+$/.test(String(v))) throw new Error(`${ph} 值非法: ${v}`);
      sql = sql.split(ph).join(`'${v}'`);
    };
    sub(':eqp', b.eqp); sub(':area', b.area);
    const rows = await engine.dbRegistry.query(req.params.name, sql);
    const shown = rows.slice(0, limit);
    const columns = shown.length ? Object.keys(shown[0]) : [];
    ok(res, { columns, rows: shown, total: rows.length, shown: shown.length });
  } catch (e) { fail(res, 400, e); }
});

// ---- 追溯历史 ----
app.get('/api/traces', (req, res) => {
  try {
    const rows = db.prepare('SELECT decision_id,eq_id,rule_id,ts,chosen_lot_id FROM decision_trace ORDER BY ts DESC LIMIT 50').all();
    ok(res, rows);
  } catch (e) { fail(res, 500, e); }
});
app.get('/api/traces/:id', (req, res) => {
  try {
    const r = db.prepare('SELECT * FROM decision_trace WHERE decision_id=?').get(req.params.id);
    if (!r) return fail(res, 404, '追溯不存在');
    ok(res, { ...r, steps: JSON.parse(r.steps_json), candidates: JSON.parse(r.candidates_json) });
  } catch (e) { fail(res, 500, e); }
});

// ---- 公告 / BBS（SiView slide 54）----
app.get('/api/notices', (req, res) => {
  try {
    const all = req.query.all === '1';
    const sql = all
      ? 'SELECT * FROM notice ORDER BY updated_at DESC'
      : 'SELECT * FROM notice WHERE published = 1 ORDER BY updated_at DESC';
    ok(res, db.prepare(sql).all().map((n) => ({ ...n, published: !!n.published })));
  } catch (e) { fail(res, 500, e); }
});
app.post('/api/notices', (req, res) => {
  try {
    const b = req.body || {};
    if (!b.title) return fail(res, 400, '缺少标题');
    const r = db.prepare('INSERT INTO notice (title,body,published,created_by,created_at,updated_at) VALUES (?,?,?,?,?,?)')
      .run(b.title, b.body || '', b.publish ? 1 : 0, b.by || 'admin', lifecycle.nowIso(), lifecycle.nowIso());
    ok(res, { id: r.lastInsertRowid });
  } catch (e) { fail(res, 400, e); }
});
app.post('/api/notices/:id/publish', (req, res) => {
  try { db.prepare('UPDATE notice SET published=1, updated_at=? WHERE id=?').run(lifecycle.nowIso(), req.params.id); ok(res, { id: req.params.id }); }
  catch (e) { fail(res, 400, e); }
});
app.post('/api/notices/:id/unpublish', (req, res) => {
  try { db.prepare('UPDATE notice SET published=0, updated_at=? WHERE id=?').run(lifecycle.nowIso(), req.params.id); ok(res, { id: req.params.id }); }
  catch (e) { fail(res, 400, e); }
});
app.delete('/api/notices/:id', (req, res) => {
  try { db.prepare('DELETE FROM notice WHERE id=?').run(req.params.id); ok(res, { id: req.params.id }); }
  catch (e) { fail(res, 400, e); }
});

app.get('/api/health', (req, res) => ok(res, { ok: true, nodeRedEditor: 'http://localhost:1880/' }));

app.listen(PORT, () => console.log(`[portal] MyRTD 门户运行于 http://localhost:${PORT}`));
