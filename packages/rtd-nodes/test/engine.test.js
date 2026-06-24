'use strict';
// 引擎纯函数 + 端到端回归测试（node --test）。以原 Java 版行为为基准。
const { test } = require('node:test');
const assert = require('node:assert');
const path = require('node:path');
const { execFileSync } = require('node:child_process');

const ROOT = path.resolve(__dirname, '..', '..', '..');
const DB = path.join(ROOT, 'data', 'rtd.sqlite');

// 每次测试前确保库存在（seed 幂等）
execFileSync(process.execPath, [path.join(ROOT, 'scripts', 'seed.js')], { stdio: 'ignore' });
process.env.RTD_DB_PATH = DB;

const { createEngine } = require('../lib');
const { Candidate } = require('../lib/candidate');

function eng() { return createEngine(DB); }

test('因子 q_time_urgency 指数曲线：越近死线越急', () => {
  const f = require('../lib/factors/q_time_urgency');
  const near = new Candidate('a', { q_time_remaining: 20, q_time_window: 240 });
  const far = new Candidate('b', { q_time_remaining: 200, q_time_window: 240 });
  assert.ok(f.compute(near) > f.compute(far));
  assert.strictEqual(new Candidate('c', { q_time_window: 0 }).attr('q_time_window'), 0);
  assert.strictEqual(f.compute(new Candidate('c', { q_time_window: 0 })), 0);
});

test('SORT keys 多键：mask_match desc 再 q_time_urgency desc', async () => {
  const e = eng();
  const d = await e.dispatch('SCANNER-03', { now: Date.parse('2026-06-13T10:00:00') });
  assert.strictEqual(d.candidates[0].lotId, 'LOT0231');
  // 末两名为需换罩(UNMATCHED)
  assert.ok(d.candidates[3].hasTag('UNMATCHED'));
  e.close();
});

test('SORT weighted 加权打分', () => {
  const e = eng();
  const sort = e.operators.get('SORT');
  const cs = [new Candidate('x', {}), new Candidate('y', {})];
  cs[0].putFactor('s', 1); cs[1].putFactor('s', 5);
  const out = sort.apply(cs, { mode: 'weighted', score: [{ factor: 's', weight: 1 }] }, {});
  assert.strictEqual(out[0].lotId, 'y'); // 高分在前
  e.close();
});

test('FILTER hard 剔除 + soft 打标', () => {
  const e = eng();
  const filter = e.operators.get('FILTER');
  const ctx = e.buildContext('SCANNER-03');
  // FILTER 谓词从属性重算（与 Java 一致），故设属性而非 factorValues
  const a = new Candidate('keep', { on_hold: 0 });
  const b = new Candidate('drop', { on_hold: 1 });
  const out = filter.apply([a, b], { rules: [{ factor: 'on_hold', mode: 'hard', op: '==', value: false }] }, ctx);
  assert.deepStrictEqual(out.map((c) => c.lotId), ['keep']);
  assert.ok(b.hasTag('FILTERED:on_hold'));
  e.close();
});

test('FILTER NOT IN：剔除 attr 在集合内的候选（如 TRAN_STAT 不属于 MI/AI）', () => {
  const e = eng();
  const filter = e.operators.get('FILTER');
  const ctx = e.buildContext('SCANNER-03');
  const cs = [
    new Candidate('a', { carrier_tran: 'MI' }),
    new Candidate('b', { carrier_tran: 'OK' }),
    new Candidate('c', { carrier_tran: 'AI' }),
    new Candidate('d', { carrier_tran: 'RDY' }),
  ];
  const out = filter.apply(cs, { rules: [{ attr: 'carrier_tran', op: 'NOT IN', value: ['MI', 'AI'], mode: 'hard' }] }, ctx);
  assert.deepStrictEqual(out.map((c) => c.lotId), ['b', 'd']);
  e.close();
});

test('FILTER anyOf 规则组：跨字段 OR（急单 或 很急 保留）', () => {
  const e = eng();
  const filter = e.operators.get('FILTER');
  const ctx = e.buildContext('SCANNER-03');
  const mk = (id, hot, urg) => new Candidate(id, { hot, urg });
  const cs = [mk('a', 1, 0), mk('b', 0, 20), mk('c', 0, 0)];
  const out = filter.apply(cs, { rules: [
    { anyOf: [{ attr: 'hot', op: '==', value: 1 }, { attr: 'urg', op: '>', value: 10 }] },
  ] }, ctx);
  assert.deepStrictEqual(out.map((c) => c.lotId).sort(), ['a', 'b']);
  // 嵌套：未HOLD 且 (急单 或 很急)
  const cs2 = [new Candidate('x', { on_hold: 0, hot: 1, urg: 0 }), new Candidate('y', { on_hold: 1, hot: 1, urg: 0 })];
  const out2 = filter.apply(cs2, { rules: [
    { allOf: [{ attr: 'on_hold', op: '==', value: 0 }, { anyOf: [{ attr: 'hot', op: '==', value: 1 }, { attr: 'urg', op: '>', value: 10 }] }] },
  ] }, ctx);
  assert.deepStrictEqual(out2.map((c) => c.lotId), ['x']);
  e.close();
});

test('按设备路由：同区不同规则', () => {
  const e = eng();
  assert.strictEqual(e.lookupRuleId('SCANNER-03'), 'litho-default');
  assert.strictEqual(e.lookupRuleId('SCANNER-04'), 'fifo-simple');
  e.close();
});

test('校验器：未注册因子被拦截', () => {
  const e = eng();
  const r = e.validate([{ op: 'DERIVE', factors: ['no_such_factor'] }]);
  assert.strictEqual(r.valid, false);
  assert.ok(r.errors.some((m) => m.includes('no_such_factor')));
  e.close();
});

test('能力目录：8 算子 + 15 因子（LIST 已精简）', () => {
  const e = eng();
  const c = e.catalog();
  assert.strictEqual(c.operators.length, 8);
  assert.strictEqual(c.factors.length, 15);
  assert.ok(c.operators.some((o) => o.op === 'GET_LOT_DATA'));
  assert.ok(c.operators.some((o) => o.op === 'GET_DATA'));
  assert.ok(!c.operators.some((o) => o.op === 'LIST'));
  e.close();
});

test('GET_LOT_DATA：选库(main)+SQL 查 lot 列表', async () => {
  const e = eng();
  const ctx = e.buildContext('SCANNER-03', Date.parse('2026-06-13T10:00:00'));
  const op = e.operators.get('GET_LOT_DATA');
  const out = await op.apply([], { conn: 'main', sql: "SELECT * FROM lot WHERE cur_eqp_id='SCANNER-03' AND wip_state='WAITING'" }, ctx);
  assert.strictEqual(out.length, 5);
  assert.ok(out.every((c) => c.lotId.startsWith('LOT')));
  // SELECT-only 守护
  await assert.rejects(op.apply([], { conn: 'main', sql: 'DELETE FROM lot' }, ctx));
  e.close();
});

test('GET_DATA 丰富候选 + FILTER 按 attr 过滤（多次查询+过滤）', async () => {
  const e = eng();
  const ctx = e.buildContext('SCANNER-03', Date.parse('2026-06-13T10:00:00'));
  const cands = await e.operators.get('GET_LOT_DATA').apply([],
    { conn: 'main', sql: "SELECT * FROM lot WHERE cur_eqp_id='SCANNER-03' AND wip_state='WAITING'" }, ctx);
  // 再查一个源，把 lot_type 作为丰富列 xtype 合并进候选
  const enriched = await e.operators.get('GET_DATA').apply(cands,
    { conn: 'main', by: 'lot_id', sql: 'SELECT lot_id, lot_type AS xtype FROM lot WHERE lot_id IN (:lot_ids)' }, ctx);
  assert.ok(enriched.every((c) => c.attr('xtype') != null));
  // 按丰富的 attr 过滤：只留 PRODUCTION
  const filtered = e.operators.get('FILTER').apply(enriched,
    { rules: [{ attr: 'xtype', op: '==', value: 'PRODUCTION', mode: 'hard' }] }, ctx);
  assert.ok(filtered.length > 0 && filtered.length < enriched.length);
  assert.ok(filtered.every((c) => c.attr('xtype') === 'PRODUCTION'));
  e.close();
});

test('GET_DATA matchKey：按候选其它键(:keys)丰富（如按 area 查）', async () => {
  const e = eng();
  const ctx = e.buildContext('SCANNER-03', Date.parse('2026-06-13T10:00:00'));
  // 候选带 area 属性；用 area 作连接键，查每个 area 的 lot 计数
  const cands = await e.operators.get('GET_LOT_DATA').apply([],
    { conn: 'main', sql: "SELECT * FROM lot WHERE cur_eqp_id='SCANNER-03' AND wip_state='WAITING'" }, ctx);
  const out = await e.operators.get('GET_DATA').apply(cands, {
    conn: 'main', matchKey: 'area', by: 'area',
    sql: 'SELECT area, COUNT(*) AS area_wip FROM lot WHERE area IN (:keys) GROUP BY area',
  }, ctx);
  assert.ok(out.every((c) => typeof c.attr('area_wip') === 'number' && c.attr('area_wip') > 0));
  e.close();
});

test('数据库连接：默认含 main(sqlite)', () => {
  const e = eng();
  const list = e.connections();
  assert.ok(list.some((c) => c.name === 'main' && c.driver === 'sqlite'));
  e.close();
});
