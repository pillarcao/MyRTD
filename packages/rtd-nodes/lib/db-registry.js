'use strict';
// 多数据库命名连接注册表。Get Lot Data 按【连接名】选择数据源。
//   - sqlite：Node 内置 node:sqlite，开箱即用（默认主库 'main'）。
//   - db2 / oracle / postgres / mysql / mssql：异步驱动，懒加载对应 npm 包；
//     未安装则抛出清晰的安装提示（POC 不强制安装重型原生驱动）。
//   - 连接定义（含密码）集中存 data/connections.json（gitignore），规则只引用连接名。
//   - 仅允许单条 SELECT（取 lot 列表，不改数据）。查询为 async。

const { DatabaseSync } = require('node:sqlite');
const fs = require('node:fs');

const DRIVER_PKG = { db2: 'ibm_db', oracle: 'oracledb', postgres: 'pg', mysql: 'mysql2', mssql: 'mssql' };

function requireDriver(driver) {
  const pkg = DRIVER_PKG[driver];
  try { return require(pkg); }
  catch { throw new Error(`数据库驱动 '${pkg}'（${driver}）未安装。请在项目根运行：npm i ${pkg}`); }
}

function cleanSelect(sql) {
  let s = String(sql || '').trim();
  if (s.endsWith(';')) s = s.slice(0, -1).trim();
  if (!/^select\s/i.test(s)) throw new Error('Get Lot Data 仅允许 SELECT 查询');
  if (s.includes(';')) throw new Error('不允许多条语句（检测到 ;）');
  return s;
}

// 行标准化：列名转小写（Oracle/DB2 默认大写）；fifo_time 文本→epoch millis（与 LIST 一致）
function normalizeRows(rows) {
  return (rows || []).map((row) => {
    const m = {};
    // 列名小写；字符串去尾部空格（DB2 CHAR 定长字段会右填充空格）
    for (const [k, v] of Object.entries(row)) m[k.toLowerCase()] = typeof v === 'string' ? v.replace(/\s+$/, '') : v;
    if (m.fifo_time != null && typeof m.fifo_time !== 'number') {
      const t = new Date(String(m.fifo_time).replace(' ', 'T')).getTime();
      if (!Number.isNaN(t)) m.fifo_time = t;
    }
    return m;
  });
}

class DbRegistry {
  constructor(defaultSqliteFile, connectionsFile) {
    this.defaultSqliteFile = defaultSqliteFile;
    this.connectionsFile = connectionsFile || null;
    this.sqliteCache = new Map();
    this.connections = {};
    this.reload();
  }

  reload() {
    this.connections = { main: { driver: 'sqlite', file: this.defaultSqliteFile } };
    if (this.connectionsFile && fs.existsSync(this.connectionsFile)) {
      try {
        const j = JSON.parse(fs.readFileSync(this.connectionsFile, 'utf8'));
        for (const [k, v] of Object.entries(j)) {
          if (k === 'main') continue; // 主库固定指向引擎库
          this.connections[k] = v;
        }
      } catch { /* 损坏的连接文件忽略 */ }
    }
  }

  /** 列出连接（不含密码），供 UI/节点选择。 */
  list() {
    return Object.entries(this.connections).map(([name, c]) => ({
      name, driver: c.driver,
      host: c.host || null, port: c.port || null, database: c.database || null,
      user: c.user || null, schema: c.schema || null,
      file: c.driver === 'sqlite' ? (c.file || '(主库)') : null,
    }));
  }

  descriptor(name) {
    const c = this.connections[name || 'main'];
    if (!c) throw new Error('未定义的数据库连接: ' + name);
    return c;
  }

  /** 异步执行 SELECT，返回标准化行。name 留空=主库。 */
  async query(name, sql) {
    const c = this.descriptor(name || 'main');
    const s = cleanSelect(sql);
    let rows;
    switch (c.driver) {
      case 'sqlite': rows = this._sqlite(c).prepare(s).all(); break;
      case 'postgres': rows = await this._pg(c, s); break;
      case 'mysql': rows = await this._mysql(c, s); break;
      case 'mssql': rows = await this._mssql(c, s); break;
      case 'oracle': rows = await this._oracle(c, s); break;
      case 'db2': rows = await this._db2(c, s); break;
      default: throw new Error('不支持的数据库驱动: ' + c.driver);
    }
    return normalizeRows(rows);
  }

  /** 连通性测试：跑一条最小 SELECT。 */
  async test(name) {
    const c = this.descriptor(name);
    const ping = c.driver === 'oracle' ? 'SELECT 1 FROM DUAL'
      : c.driver === 'db2' ? 'SELECT 1 FROM SYSIBM.SYSDUMMY1'
        : 'SELECT 1';
    await this.query(name, ping);
    return { name, driver: c.driver, ok: true };
  }

  save(name, descriptor) {
    if (name === 'main') throw new Error('主库连接不可覆盖');
    this.connections[name] = descriptor;
    this._persist();
  }

  remove(name) {
    if (name === 'main') throw new Error('不能删除主库连接');
    delete this.connections[name];
    this._persist();
  }

  _persist() {
    if (!this.connectionsFile) return;
    const out = {};
    for (const [k, v] of Object.entries(this.connections)) { if (k !== 'main') out[k] = v; }
    fs.writeFileSync(this.connectionsFile, JSON.stringify(out, null, 2));
  }

  _sqlite(c) {
    const f = c.file || this.defaultSqliteFile;
    let conn = this.sqliteCache.get(f);
    if (!conn) { conn = new DatabaseSync(f, { readOnly: true }); this.sqliteCache.set(f, conn); }
    return conn;
  }

  async _pg(c, sql) {
    const { Client } = requireDriver('postgres');
    const cl = new Client({ host: c.host, port: c.port, database: c.database, user: c.user, password: c.password });
    await cl.connect();
    try { return (await cl.query(sql)).rows; } finally { await cl.end(); }
  }

  async _mysql(c, sql) {
    requireDriver('mysql'); // 确保 mysql2 已安装
    const mysql = require('mysql2/promise');
    const conn = await mysql.createConnection({ host: c.host, port: c.port, user: c.user, password: c.password, database: c.database });
    try { const [rows] = await conn.query(sql); return rows; } finally { await conn.end(); }
  }

  async _mssql(c, sql) {
    const mssql = requireDriver('mssql');
    const pool = await mssql.connect({ server: c.host, port: c.port, database: c.database, user: c.user, password: c.password, options: { trustServerCertificate: true } });
    try { return (await pool.request().query(sql)).recordset; } finally { await pool.close(); }
  }

  async _oracle(c, sql) {
    const oracledb = requireDriver('oracle');
    const conn = await oracledb.getConnection({ user: c.user, password: c.password, connectString: `${c.host}:${c.port}/${c.database}` });
    try { return (await conn.execute(sql, [], { outFormat: oracledb.OUT_FORMAT_OBJECT })).rows; } finally { await conn.close(); }
  }

  async _db2(c, sql) {
    const ibmdb = requireDriver('db2');
    const cs = `DATABASE=${c.database};HOSTNAME=${c.host};PORT=${c.port};PROTOCOL=TCPIP;UID=${c.user};PWD=${c.password};`;
    const conn = await ibmdb.open(cs);
    try { return await conn.query(sql); } finally { await conn.close(); }
  }

  close() {
    for (const d of this.sqliteCache.values()) { try { d.close(); } catch { /* */ } }
    this.sqliteCache.clear();
  }
}

module.exports = { DbRegistry, DRIVER_PKG };
