#!/usr/bin/env node
// 把 data/templates/*.json 追加/更新到已有库（非破坏，不重建数据）。
'use strict';
const { DatabaseSync } = require('node:sqlite');
const path = require('node:path');
const { loadTemplates } = require('./templates');

const dbPath = process.env.RTD_DB_PATH || path.join(__dirname, '..', 'data', 'rtd.sqlite');
const db = new DatabaseSync(dbPath);
const loaded = loadTemplates(db);
db.close();
console.log('[templates] 已加载模板:', loaded.join(', ') || '(无)');
