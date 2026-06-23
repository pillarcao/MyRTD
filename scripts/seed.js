#!/usr/bin/env node
// 重建 data/rtd.sqlite：执行 schema.sql + seed.sql。
// 使用 Node 内置 node:sqlite（无原生依赖），Node >= 22.9。
'use strict';

const { DatabaseSync } = require('node:sqlite');
const fs = require('node:fs');
const path = require('node:path');

const dataDir = path.join(__dirname, '..', 'data');
const dbPath = path.join(dataDir, 'rtd.sqlite');
const force = process.argv.includes('--force');

// 安全：默认不覆盖已有库（保护用户已建的规则/连接）；--force 才重建
if (fs.existsSync(dbPath) && !force) {
  console.log('[seed] 数据库已存在，跳过（如需重建演示数据：npm run seed:force）:', dbPath);
  process.exit(0);
}

// 重建（首次或 --force），保证可重复
for (const f of [dbPath, dbPath + '-wal', dbPath + '-shm']) {
  if (fs.existsSync(f)) fs.rmSync(f);
}

const { loadTemplates } = require('./templates');

const db = new DatabaseSync(dbPath);
db.exec('PRAGMA journal_mode = WAL;');
db.exec(fs.readFileSync(path.join(dataDir, 'schema.sql'), 'utf8'));
db.exec(fs.readFileSync(path.join(dataDir, 'seed.sql'), 'utf8'));
loadTemplates(db); // data/templates/*.json → is_template 规则

const counts = ['equipment', 'lot', 'reticle', 'rtd_rule', 'eqp_rule', 'wv_dsublot']
  .map((t) => `${t}=${db.prepare(`SELECT count(*) c FROM ${t}`).get().c}`)
  .join('  ');

db.close();
console.log('[seed] rebuilt', dbPath);
console.log('[seed] rows:', counts);
