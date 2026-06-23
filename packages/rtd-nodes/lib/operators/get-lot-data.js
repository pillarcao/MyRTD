'use strict';
// GET_LOT_DATA 算子：选择数据库连接 + SQL 查询 lot 列表（数据源，忽略上游输入）。
// 对应 SiView 的 Data Input Node + Database Configuration（slide 33/36）。
const { Candidate } = require('../candidate');
const { ParamType, scalar, meta } = require('./paramspec');

module.exports = {
  op: 'GET_LOT_DATA',
  describe() {
    return meta('GET_LOT_DATA', '取Lot数据(选库+SQL)',
      '选择数据库连接并用 SQL 查询 lot 列表（结果须含 lot_id 列）。数据源算子，支持 SQLite/DB2/Oracle/PostgreSQL/MySQL/MSSQL。', [
        scalar('conn', '数据库连接', ParamType.STRING, false, 'main', '命名连接（默认 main 主库；DB2/Oracle 等在“数据库连接”页配置）'),
        scalar('sql', 'SQL 查询', ParamType.STRING, true,
          "SELECT * FROM lot WHERE wip_state = 'WAITING'", 'SELECT 语句，返回 lot 列表'),
      ]);
  },
  async apply(_in, config, ctx) {
    if (!ctx.dbRegistry) throw new Error('运行环境缺少 dbRegistry，无法执行 Get Lot Data');
    if (!config.sql) throw new Error('Get Lot Data 缺少 sql');
    const rows = await ctx.dbRegistry.query(config.conn || config.file || 'main', config.sql);
    return rows.map((r) => new Candidate(String(r.lot_id), r));
  },
};
