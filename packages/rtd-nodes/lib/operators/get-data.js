'use strict';
// GET_DATA 算子（数据丰富/取数，SiView "data retrieval"）：
// 对【当前候选】批量再查一个数据源，按 key 把结果列合并进每个候选，供后续 FILTER/SORT 使用。
// 典型：Get Lot Data 取 WIP 后，再查 逻辑recipe / qtime / 片盒状态 等补到候选上，再过滤。
const { ParamType, scalar, meta } = require('./paramspec');

// 把 SQL 里的占位符替换为安全字面量：:eqp / :area（来自 ctx），:lot_ids（当前候选列表）
function bind(sql, ctx, candidates) {
  const safe = (v, name) => {
    if (v == null) throw new Error(`SQL 用到 ${name} 但为空`);
    if (!/^[A-Za-z0-9._$#-]+$/.test(String(v))) throw new Error(`${name} 含非法字符: ${v}`);
    return `'${v}'`;
  };
  let out = sql;
  if (out.includes(':lot_ids')) {
    const ids = candidates.map((c) => safe(c.lotId, 'lot_id')).join(',') || "''";
    out = out.split(':lot_ids').join(ids);
  }
  if (out.includes(':eqp')) out = out.split(':eqp').join(safe(ctx.equipmentId, ':eqp'));
  if (out.includes(':area')) out = out.split(':area').join(safe(ctx.area, ':area'));
  return out;
}

module.exports = {
  op: 'GET_DATA',
  describe() {
    return meta('GET_DATA', '取数据(丰富候选)',
      '对当前候选批量再查一个源，按 key 合并结果列到候选（用于逻辑recipe/qtime/片盒态等再查）。', [
        scalar('conn', '数据库连接', ParamType.STRING, false, 'main', '命名连接，默认 main'),
        scalar('by', '连接键', ParamType.STRING, false, 'lot_id', '结果中与候选 lot_id 对应的列（默认 lot_id）'),
        scalar('sql', 'SQL 查询', ParamType.STRING, true,
          "SELECT lot_id, '...' AS some_col FROM ... WHERE lot_id IN (:lot_ids)",
          'SELECT，结果含连接键列；支持 :lot_ids（当前候选）/ :eqp / :area'),
        scalar('prefix', '列前缀', ParamType.STRING, false, null, '可选，给合并的列名加前缀，避免覆盖'),
      ]);
  },
  async apply(input, config, ctx) {
    if (!ctx.dbRegistry) throw new Error('运行环境缺少 dbRegistry');
    if (!config.sql) throw new Error('GET_DATA 缺少 sql');
    if (!input || input.length === 0) return input; // 无候选，无需丰富
    const by = (config.by || 'lot_id').toLowerCase();
    const sql = bind(config.sql, ctx, input);
    const rows = await ctx.dbRegistry.query(config.conn || 'main', sql);

    const byKey = new Map();
    for (const r of rows) byKey.set(String(r[by]), r);

    for (const c of input) {
      const row = byKey.get(String(c.lotId));
      if (!row) continue;
      for (const [k, v] of Object.entries(row)) {
        if (k === by) continue;
        c.attributes[config.prefix ? config.prefix + k : k] = v;
      }
    }
    return input;
  },
};
