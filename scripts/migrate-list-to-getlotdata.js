#!/usr/bin/env node
// 一次性迁移：把规则里的 LIST 步替换为 GET_LOT_DATA(conn=main, SQL)。
'use strict';
const { DatabaseSync } = require('node:sqlite');
const path = require('node:path');

const dbPath = process.env.RTD_DB_PATH || path.join(__dirname, '..', 'data', 'rtd.sqlite');

// LIST 配置 → 等价 SQL（针对本地 lot 表，按设备路由）
function listToSql(cfg) {
  if (cfg.sql && String(cfg.sql).trim()) return String(cfg.sql); // 原生 SQL 原样保留（已支持 :eqp/:area）
  const ws = cfg.wipStates && cfg.wipStates.length ? cfg.wipStates : ['WAITING', 'RUNNABLE'];
  let sql = 'SELECT * FROM lot WHERE cur_eqp_id = :eqp';
  sql += ` AND wip_state IN (${ws.map((s) => `'${s}'`).join(',')})`;
  for (const c of cfg.where || []) {
    const op = c.op === '==' ? '=' : (c.op || '=');
    if (String(op).toUpperCase() === 'IN') {
      const vals = Array.isArray(c.value) ? c.value : [c.value];
      sql += ` AND ${c.column} IN (${vals.map((v) => `'${v}'`).join(',')})`;
    } else {
      const v = typeof c.value === 'number' ? c.value : `'${c.value}'`;
      sql += ` AND ${c.column} ${op} ${v}`;
    }
  }
  return sql;
}

const db = new DatabaseSync(dbPath);
const rows = db.prepare('SELECT id, pipeline_json FROM rtd_rule').all();
let n = 0;
for (const r of rows) {
  const pipe = JSON.parse(r.pipeline_json);
  let changed = false;
  const out = pipe.map((step) => {
    if (step.op !== 'LIST') return step;
    changed = true;
    return { op: 'GET_LOT_DATA', conn: 'main', sql: listToSql(step) };
  });
  if (changed) {
    db.prepare('UPDATE rtd_rule SET pipeline_json=?, updated_at=? WHERE id=?')
      .run(JSON.stringify(out), new Date().toISOString().replace('T', ' ').slice(0, 19), r.id);
    n += 1;
    console.log('  迁移:', r.id);
  }
}
db.close();
console.log(`[migrate] LIST→GET_LOT_DATA 完成，${n} 条规则`);
