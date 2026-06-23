'use strict';
// GET_LOT_DATA 算子：选择数据库连接 + SQL 查询 lot 列表（数据源，忽略上游输入）。
// 对应 SiView 的 Data Input Node + Database Configuration（slide 33/36）。
const { Candidate } = require('../candidate');
const { ParamType, scalar, meta } = require('./paramspec');

// 把 SQL 里的 :eqp / :area 替换为当前设备/工序区（按设备路由必需）。
// 安全：值仅允许字母数字 . _ -，否则拒绝，避免注入。
function bindPlaceholders(sql, ctx) {
  const safe = (v, name) => {
    if (v == null) throw new Error(`SQL 用到 ${name} 但上下文为空`);
    if (!/^[A-Za-z0-9._$#-]+$/.test(String(v))) throw new Error(`${name} 含非法字符: ${v}`);
    return `'${v}'`;
  };
  let out = sql;
  if (out.includes(':eqp')) out = out.split(':eqp').join(safe(ctx.equipmentId, ':eqp'));
  if (out.includes(':area')) out = out.split(':area').join(safe(ctx.area, ':area'));
  return out;
}

module.exports = {
  op: 'GET_LOT_DATA',
  describe() {
    return meta('GET_LOT_DATA', '取候选 LOT LIST',
      '选择数据库连接并用 SQL 查询候选 lot 列表（结果须含 lot_id 列）。取候选数据源算子，支持 SQLite/DB2/Oracle/PostgreSQL/MySQL/MSSQL。', [
        scalar('conn', '数据库连接', ParamType.STRING, false, 'main', '命名连接（默认 main 主库；DB2/Oracle 等在“数据库连接”页配置）'),
        scalar('sql', 'SQL 查询', ParamType.STRING, true,
          "SELECT * FROM lot WHERE wip_state = 'WAITING'", 'SELECT 语句，返回 lot 列表'),
      ]);
  },
  async apply(_in, config, ctx) {
    if (!ctx.dbRegistry) throw new Error('运行环境缺少 dbRegistry，无法执行 Get Lot Data');
    if (!config.sql) throw new Error('Get Lot Data 缺少 sql');
    const sql = bindPlaceholders(config.sql, ctx);
    const rows = await ctx.dbRegistry.query(config.conn || config.file || 'main', sql);
    return rows.map((r) => new Candidate(String(r.lot_id), r));
  },
};
