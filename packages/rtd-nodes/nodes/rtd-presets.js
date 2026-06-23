'use strict';
// SiView 式预置节点运行时：每个预置按其 ops（DERIVE+SORT/FILTER）依次作用于 msg.candidates。
module.exports = function (RED) {
  const { getEngine, registerAdmin } = require('./_engine');
  registerAdmin(RED);
  const { PRESETS } = require('../lib/presets');

  PRESETS.forEach((p) => {
    function Node(config) {
      RED.nodes.createNode(this, config);
      const node = this;
      node.on('input', async (msg, send, done) => {
        try {
          const eng = getEngine();
          if (!msg.ctx) throw new Error('msg.ctx 缺失：管道首端应为 派工入口');
          if (!Array.isArray(msg.candidates)) msg.candidates = [];
          if (!msg.trace) msg.trace = { steps: [] };
          const before0 = msg.candidates.length;
          for (const step of p.ops) {
            const op = eng.operators.get(step.op);
            const beforeArr = msg.candidates;
            const t0 = process.hrtime.bigint();
            msg.candidates = await op.apply(beforeArr, step.config, msg.ctx);
            const ms = Number(process.hrtime.bigint() - t0) / 1e6;
            msg.trace.steps.push({ op: step.op, inputCount: beforeArr.length, outputCount: msg.candidates.length, elapsedMs: Number(ms.toFixed(3)), preset: p.type });
            if (step.op === 'FILTER') {
              const survived = new Set(msg.candidates);
              msg.filtered = (msg.filtered || []).concat(beforeArr.filter((c) => !survived.has(c)));
            }
          }
          node.status({ fill: 'blue', shape: 'dot', text: `${before0}→${msg.candidates.length}` });
          send(msg);
          done();
        } catch (e) {
          node.status({ fill: 'red', shape: 'ring', text: e.message });
          done(e);
        }
      });
    }
    RED.nodes.registerType(p.type, Node);
  });
};
