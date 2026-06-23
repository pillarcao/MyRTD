'use strict';
// SQLite 状态视图（移植 app/JdbcStateView.java，改为按设备取候选）。
// 使用 Node 内置 node:sqlite，无原生依赖。
// 行标准化：列名本就小写；fifo_time(文本时间) → epoch millis；JSON 列解析为数组。

const { DatabaseSync } = require('node:sqlite');
const path = require('node:path');

const ALLOWED_SOURCES = new Set(['lot']);
const LOT_COLUMNS = new Set([
  'lot_id', 'area', 'cur_eqp_id', 'step', 'recipe', 'required_reticle', 'wip_state',
  'q_time_remaining', 'q_time_window', 'cr', 'hot_lot', 'kitted',
  'fifo_time', 'lot_type', 'lot_cat', 'data_quality', 'updated_at',
]);
const ALLOWED_OPS = new Set(['=', '!=', '<>', '<', '<=', '>', '>=', 'IN', 'LIKE']);

function defaultDbPath() {
  return process.env.RTD_DB_PATH || path.resolve(__dirname, '..', '..', '..', 'data', 'rtd.sqlite');
}

function toMillis(v) {
  if (v == null) return v;
  if (typeof v === 'number') return v;
  const t = new Date(String(v).replace(' ', 'T')).getTime();
  return Number.isNaN(t) ? v : t;
}

function normalizeRow(row) {
  const m = {};
  for (const [k, v] of Object.entries(row)) m[k.toLowerCase()] = v;
  if ('fifo_time' in m) m.fifo_time = toMillis(m.fifo_time);
  return m;
}

class StateView {
  constructor(dbPath) {
    this.db = new DatabaseSync(dbPath || defaultDbPath(), { readOnly: false });
  }

  close() { this.db.close(); }

  raw() { return this.db; }

  /** 取某设备在指定 WIP 状态下的候选 lot（LIST 默认路径，按设备路由）。 */
  wipForEquipment(eqpId, wipStates) {
    if (!wipStates || wipStates.length === 0) return [];
    const ph = wipStates.map(() => '?').join(',');
    const sql = `SELECT * FROM lot WHERE cur_eqp_id = ? AND wip_state IN (${ph})`;
    return this.db.prepare(sql).all(eqpId, ...wipStates).map(normalizeRow);
  }

  /** 动态取候选（结构化条件 或 原生 SELECT）。scope = { equipmentId, area }。 */
  query(q, scope) {
    return q && q.sql && q.sql.trim() ? this._rawQuery(q.sql, scope) : this._structuredQuery(q, scope);
  }

  _structuredQuery(q, scope) {
    let source = (q.source || '').trim().toLowerCase();
    if (source === '' || source === 'area_wip') source = 'lot';
    if (!ALLOWED_SOURCES.has(source)) throw new Error(`不允许的数据源: ${q.source}（仅 lot）`);

    const clauses = ['cur_eqp_id = ?'];          // RTD 派工按设备收口（不走 area）
    const args = [scope.equipmentId];
    for (const c of q.where || []) {
      const col = (c.column || '').trim().toLowerCase();
      if (!LOT_COLUMNS.has(col)) throw new Error(`不允许的列: ${c.column}`);
      const op = normalizeOp(c.op);
      if (op === 'IN') {
        const vals = Array.isArray(c.value) ? c.value : [c.value];
        if (vals.length === 0) continue;
        clauses.push(`${col} IN (${vals.map(() => '?').join(',')})`);
        args.push(...vals);
      } else {
        clauses.push(`${col} ${op} ?`);
        args.push(c.value);
      }
    }
    const sql = `SELECT * FROM ${source} WHERE ${clauses.join(' AND ')}`;
    return this.db.prepare(sql).all(...args).map(normalizeRow);
  }

  _rawQuery(raw, scope) {
    let sql = raw.trim();
    if (sql.endsWith(';')) sql = sql.slice(0, -1).trim();
    if (!/^select\s/i.test(sql)) throw new Error('仅允许 SELECT 查询');
    if (sql.includes(';')) throw new Error('不允许多条语句（检测到 ;）');
    const args = [];
    let bound = '';
    let i = 0;
    while (i < sql.length) {
      if (sql.startsWith(':eqp', i)) { bound += '?'; args.push(scope.equipmentId); i += 4; }
      else if (sql.startsWith(':area', i)) { bound += '?'; args.push(scope.area); i += 5; }
      else { bound += sql[i]; i += 1; }
    }
    return this.db.prepare(bound).all(...args).map(normalizeRow);
  }

  /** 设备属性快照（mounted_reticles / qual_recipes 解析为数组）。 */
  equipment(eqpId) {
    const row = this.db.prepare('SELECT * FROM equipment WHERE eq_id = ?').get(eqpId);
    if (!row) return null;
    const m = normalizeRow(row);
    m.mounted_reticles = parseJsonArray(m.mounted_reticles);
    m.qual_recipes = parseJsonArray(m.qual_recipes);
    return m;
  }

  /** 某工序区 WIP 数（瓶颈/WIP 上限因子用，area 在此为合法语义）。 */
  wipCount(area) {
    const r = this.db.prepare('SELECT COUNT(*) c FROM lot WHERE area = ?').get(area);
    return r ? r.c : 0;
  }
}

function normalizeOp(op) {
  let o = (op == null ? '=' : String(op).trim().toUpperCase());
  if (o === '==') o = '=';
  if (!ALLOWED_OPS.has(o)) throw new Error(`不允许的比较算子: ${op}`);
  return o;
}

function parseJsonArray(json) {
  if (json == null) return [];
  if (Array.isArray(json)) return json;
  try { const v = JSON.parse(String(json)); return Array.isArray(v) ? v : []; }
  catch { return []; }
}

module.exports = { StateView, defaultDbPath };
