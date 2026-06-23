'use strict';
// rtd-get-lot-data（Get Lot Data，数据源）：选 rtd-db 连接 + SQL → 查询 lot 列表为候选集。
module.exports = function (RED) {
  const { getEngine, registerAdmin } = require('./_engine');
  registerAdmin(RED);

  function Node(config) {
    RED.nodes.createNode(this, config);
    const node = this;
    node.on('input', async (msg, send, done) => {
      try {
        const eng = getEngine();
        if (!msg.ctx) throw new Error('msg.ctx 缺失：管道首端应为 rtd-mes-in 建立上下文');
        if (!msg.trace) msg.trace = { steps: [] };
        const conn = config.conn || 'main';

        const op = eng.operators.get('GET_LOT_DATA');
        const before = Array.isArray(msg.candidates) ? msg.candidates.length : 0;
        const t0 = process.hrtime.bigint();
        msg.candidates = await op.apply(msg.candidates || [], { conn, sql: config.sql }, msg.ctx);
        const ms = Number(process.hrtime.bigint() - t0) / 1e6;
        msg.trace.steps.push({ op: 'GET_LOT_DATA', inputCount: before, outputCount: msg.candidates.length, elapsedMs: Number(ms.toFixed(3)) });

        node.status({ fill: 'blue', shape: 'dot', text: `${msg.candidates.length} lots (${ms.toFixed(1)}ms)` });
        send(msg);
        done();
      } catch (e) {
        node.status({ fill: 'red', shape: 'ring', text: e.message });
        done(e);
      }
    });
  }
  RED.nodes.registerType('rtd-get-lot-data', Node);
};
