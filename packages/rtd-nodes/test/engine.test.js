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

test('SORT keys 多键：mask_match desc 再 q_time_urgency desc', () => {
  const e = eng();
  const d = e.dispatch('SCANNER-03', { now: Date.parse('2026-06-13T10:00:00') });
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

test('按设备路由：同区不同规则', () => {
  const e = eng();
  assert.strictEqual(e.lookupRuleId('SCANNER-03'), 'litho-default');
  assert.strictEqual(e.lookupRuleId('SCANNER-04'), 'fifo-simple');
  e.close();
});

test('WaferView MES：6 候选剔除 3 → 推荐 LOTA0002-01', () => {
  const e = eng();
  const d = e.dispatchViaMes('WaferView', 'WV-CMP-01', { now: Date.parse('2026-06-19T10:00:00') });
  const list = d.trace.steps.find((s) => s.op === 'LIST');
  const filter = d.trace.steps.find((s) => s.op === 'FILTER');
  assert.strictEqual(list.outputCount, 6);
  assert.strictEqual(filter.outputCount, 3);
  assert.strictEqual(d.candidates[0].lotId, 'LOTA0002-01');
  assert.strictEqual(d.trace.filtered.length, 3);
  e.close();
});

test('校验器：未注册因子被拦截', () => {
  const e = eng();
  const r = e.validate([{ op: 'DERIVE', factors: ['no_such_factor'] }]);
  assert.strictEqual(r.valid, false);
  assert.ok(r.errors.some((m) => m.includes('no_such_factor')));
  e.close();
});

test('能力目录：7 算子 + 15 因子', () => {
  const e = eng();
  const c = e.catalog();
  assert.strictEqual(c.operators.length, 7);
  assert.strictEqual(c.factors.length, 15);
  e.close();
});
