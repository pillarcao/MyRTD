'use strict';
// 加载 data/templates/*.json 为规则（is_template）。参数化插入，避免 SQL 转义问题。
// 被 seed.js（建库时）与 load-templates.js（对已有库追加）共用。
const fs = require('node:fs');
const path = require('node:path');

const dir = path.join(__dirname, '..', 'data', 'templates');
const nowIso = () => new Date().toISOString().replace('T', ' ').slice(0, 19);

function loadTemplates(db) {
  if (!fs.existsSync(dir)) return [];
  const loaded = [];
  for (const f of fs.readdirSync(dir)) {
    if (!f.endsWith('.json')) continue;
    const t = JSON.parse(fs.readFileSync(path.join(dir, f), 'utf8'));
    db.prepare(
      `INSERT OR REPLACE INTO rtd_rule
         (id,name,function_code,trigger_type,pipeline_json,version,status,is_template,enabled,updated_at)
       VALUES (?,?,?,?,?,?,?,?,?,?)`,
    ).run(
      t.id, t.name || t.id, t.function_code || 'WhatNextLotList', 'EQUIPMENT_IDLE',
      JSON.stringify(t.pipeline), 1, t.status || 'RELEASED', t.is_template ? 1 : 0, 1, nowIso(),
    );
    loaded.push(t.id);
  }
  return loaded;
}

module.exports = { loadTemplates };
