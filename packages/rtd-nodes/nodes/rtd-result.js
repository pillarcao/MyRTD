'use strict';
// rtd-result（输出）：汇总有序候选 + 决策追溯（含被硬过滤剔除的候选及原因），可选落库。
module.exports = function (RED) {
  const { getEngine } = require('./_engine');

  function Node(config) {
    RED.nodes.createNode(this, config);
    const node = this;
    node.on('input', (msg, send, done) => {
      try {
        const eng = getEngine();
        const ctx = msg.ctx;
        if (!ctx) throw new Error('msg.ctx 缺失');
        const cands = msg.candidates || [];
        const candidateTraces = eng.interpreter._candidateTraces(cands, ctx);
        const filteredTraces = eng.interpreter._candidateTraces(msg.filtered || [], ctx);

        const ruleId = config.ruleId || msg.ruleId || (msg.trace && msg.trace.ruleId) || 'adhoc';
        const trace = {
          decisionId: msg.trace ? msg.trace.decisionId : null,
          equipmentId: msg.eqpId,
          ruleId,
          ts: msg.trace ? msg.trace.ts : ctx.now,
          steps: msg.trace ? msg.trace.steps : [],
          candidates: candidateTraces,
          filtered: filteredTraces,
        };

        if (config.persist) {
          try {
            eng.persistTrace({ ruleId, candidates: cands, trace });
          } catch (persistErr) {
            node.warn('决策追溯落库失败（不影响派工结果）: ' + persistErr.message);
          }
        }

        msg.payload = {
          equipmentId: msg.eqpId,
          ruleId: trace.ruleId,
          recommended: candidateTraces[0] || null,
          candidates: candidateTraces,
          filtered: filteredTraces,
          steps: trace.steps,
        };
        node.status({ fill: 'green', shape: 'dot', text: 'top: ' + (candidateTraces[0] ? candidateTraces[0].lotId : '∅') });
        send(msg);
        done();
      } catch (e) {
        node.status({ fill: 'red', shape: 'ring', text: e.message });
        done(e);
      }
    });
  }
  RED.nodes.registerType('rtd-result', Node);
};
