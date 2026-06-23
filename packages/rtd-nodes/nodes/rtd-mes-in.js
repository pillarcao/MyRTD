'use strict';
// rtd-mes-in（触发/入口）：接收派工请求（msg.eqpId 或配置 eqpId），按设备建立决策上下文。
// 对应 SiView：mmserver → RTD 的 HTTP 调用入口（按 eqpID 路由）。
const crypto = require('node:crypto');

module.exports = function (RED) {
  const { getEngine, registerAdmin } = require('./_engine');
  registerAdmin(RED);

  function Node(config) {
    RED.nodes.createNode(this, config);
    const node = this;
    node.on('input', (msg, send, done) => {
      try {
        const eng = getEngine();
        const eqpId = msg.eqpId
          || (msg.req && msg.req.params && msg.req.params.eqpId)
          || (msg.payload && msg.payload.eqpId)
          || config.eqpId;
        if (!eqpId) throw new Error('缺少 eqpId（msg.eqpId / msg.payload.eqpId / 节点配置）');
        const now = msg.now || (msg.payload && msg.payload.now) || Date.now();
        const product = msg.product || (msg.payload && msg.payload.product) || config.product;

        msg.eqpId = eqpId;
        // 选了 MES 产品 → 候选/设备来自该 MES 适配器快照；否则走规范化 lot/equipment 表
        msg.ctx = product ? eng.buildMesContext(product, eqpId, now) : eng.buildContext(eqpId, now);
        msg.candidates = [];
        msg.filtered = [];
        msg.trace = {
          decisionId: msg.decisionId || crypto.randomUUID(),
          equipmentId: eqpId,
          ts: now,
          steps: [],
        };
        node.status({ fill: 'grey', shape: 'dot', text: eqpId });
        send(msg);
        done();
      } catch (e) {
        node.status({ fill: 'red', shape: 'ring', text: e.message });
        done(e);
      }
    });
  }
  RED.nodes.registerType('rtd-mes-in', Node);
};
