'use strict';
// GET_DATA 算子（数据丰富/取数，SiView "data retrieval"）：
// 对【当前候选】批量再查一个源，按候选上的某个键(matchKey) join 结果列(by)，合并进每个候选。
// 默认按 lot_id；也可按候选其它键(如 cst_id / cur_eqp_id)查相关表(片盒/设备)，供后续 FILTER/SORT 用。
const { ParamType, scalar, meta } = require('./paramspec');

// 占位符替换为安全字面量：:eqp/:area（ctx），:lot_ids（候选 lot_id），:keys（候选 matchKey 值集）
function bind(sql, ctx, candidates, keyOf) {
  const safe = (v, name) => {
    if (v == null || v === '') throw new Error(`SQL 用到 ${name} 但值为空`);
    if (!/^[A-Za-z0-9._$#-]+$/.test(String(v))) throw new Error(`${name} 含非法字符: ${v}`);
    return `'${v}'`;
  };
  const csv = (vals) => [...new Set(vals.filter((v) => v != null && v !== ''))].map((v) => safe(v, ':keys')).join(',') || "''";
  let out = sql;
  if (out.includes(':lot_ids')) out = out.split(':lot_ids').join(csv(candidates.map((c) => c.lotId)));
  if (out.includes(':keys')) out = out.split(':keys').join(csv(candidates.map(keyOf)));
  if (out.includes(':eqp')) out = out.split(':eqp').join(safe(ctx.equipmentId, ':eqp'));
  if (out.includes(':area')) out = out.split(':area').join(safe(ctx.area, ':area'));
  return out;
}

module.exports = {
  op: 'GET_DATA',
  describe() {
    return meta('GET_DATA', '取数据(丰富候选)',
      '对当前候选批量再查一个源，按候选键合并结果列到候选（逻辑recipe/qtime/片盒/设备等再查）。', [
        scalar('conn', '数据库连接', ParamType.STRING, false, 'main', '命名连接，默认 main'),
        scalar('matchKey', '候选连接键', ParamType.STRING, false, 'lot_id', '用候选的哪个属性去 join（默认 lot_id；可填 cst_id / cur_eqp_id 等）'),
        scalar('by', '结果连接列', ParamType.STRING, false, 'lot_id', '结果中与候选连接键对应的列名（默认 lot_id）'),
        scalar('sql', 'SQL 查询', ParamType.STRING, true,
          'SELECT lot_id, ... FROM ... WHERE lot_id IN (:lot_ids)',
          'SELECT，结果含连接列；占位符 :keys（候选 matchKey 值集；matchKey=lot_id 时即 :lot_ids）/ :eqp / :area'),
        scalar('prefix', '列前缀', ParamType.STRING, false, null, '可选，给合并的列名加前缀，避免覆盖'),
      ]);
  },
  async apply(input, config, ctx) {
    if (!ctx.dbRegistry) throw new Error('运行环境缺少 dbRegistry');
    if (!config.sql) throw new Error('GET_DATA 缺少 sql');
    if (!input || input.length === 0) return input;
    const matchKey = config.matchKey && config.matchKey !== 'lot_id' ? config.matchKey : null;
    const keyOf = (c) => (matchKey ? c.attr(matchKey) : c.lotId); // 候选侧 join 键
    const by = (config.by || 'lot_id').toLowerCase();             // 结果侧 join 列

    const sql = bind(config.sql, ctx, input, keyOf);
    const rows = await ctx.dbRegistry.query(config.conn || 'main', sql);

    const byKey = new Map();
    for (const r of rows) byKey.set(String(r[by]), r);

    for (const c of input) {
      const row = byKey.get(String(keyOf(c)));
      if (!row) continue;
      for (const [k, v] of Object.entries(row)) {
        if (k === by) continue;
        c.attributes[config.prefix ? config.prefix + k : k] = v;
      }
    }
    return input;
  },
};
