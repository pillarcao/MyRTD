'use strict';
// Node-RED 节点共享：单例引擎 + 通用算子节点工厂 + admin 端点（catalog/validate）。
const { createEngine } = require('../lib');

let engine;
function getEngine() {
  if (!engine) engine = createEngine(process.env.RTD_DB_PATH);
  return engine;
}

let adminRegistered = false;
function registerAdmin(RED) {
  if (adminRegistered) return;
  adminRegistered = true;

  // 部署后自动把带 rtd-rule 标记的 flow 写回 rtd_rule（无需手动同步）
  const { syncDeployedFlows } = require('../lib/flowsync');
  RED.events.on('flows:started', (evt) => {
    try { syncDeployedFlows(RED, getEngine(), evt && evt.config && evt.config.flows); }
    catch (e) { RED.log.warn('[rtd] flow 自动写回失败: ' + e.message); }
  });
  // 能力目录：供节点编辑面板动态生成因子/算子下拉
  RED.httpAdmin.get('/rtd/catalog', (req, res) => {
    try { res.json(getEngine().catalog()); }
    catch (e) { res.status(500).json({ error: String(e.message) }); }
  });
  // 校验一段 pipeline
  RED.httpAdmin.post('/rtd/validate', (req, res) => {
    try { res.json(getEngine().validate(req.body && req.body.pipeline)); }
    catch (e) { res.status(400).json({ error: String(e.message) }); }
  });
  // 命名数据库连接（供 Get Lot Data 节点下拉选择）
  RED.httpAdmin.get('/rtd/connections', (req, res) => {
    try { getEngine().reloadConnections(); res.json(getEngine().connections()); }
    catch (e) { res.status(500).json({ error: String(e.message) }); }
  });
}

function parseConfig(raw) {
  if (raw == null || raw === '') return {};
  if (typeof raw === 'object') return raw;
  try { return JSON.parse(raw); } catch { throw new Error('节点配置 JSON 解析失败'); }
}

/**
 * 通用算子节点：把节点配置(cfg, JSON)作为算子 config，对 msg.candidates 施加变换，
 * 并把本步执行轨迹追加到 msg.trace.steps（含 before/after 与耗时）。
 */
function makeOperatorNode(RED, type, opKey) {
  registerAdmin(RED);
  function Node(config) {
    RED.nodes.createNode(this, config);
    const node = this;
    node.on('input', async (msg, send, done) => {
      try {
        const eng = getEngine();
        const op = eng.operators.get(opKey);
        if (!msg.ctx) throw new Error('msg.ctx 缺失：管道首端应为 rtd-mes-in 建立上下文');
        if (!Array.isArray(msg.candidates)) msg.candidates = [];
        if (!msg.trace) msg.trace = { steps: [] };

        const cfg = parseConfig(config.cfg);
        const beforeArr = msg.candidates;
        const before = beforeArr.length;
        const t0 = process.hrtime.bigint();
        msg.candidates = await op.apply(beforeArr, cfg, msg.ctx);
        const ms = Number(process.hrtime.bigint() - t0) / 1e6;
        msg.trace.steps.push({ op: opKey, inputCount: before, outputCount: msg.candidates.length, elapsedMs: Number(ms.toFixed(3)) });

        // FILTER 硬剔除的候选连同原因（标签）留存，供 rtd-result 追溯（可拔查）
        if (opKey === 'FILTER') {
          const survived = new Set(msg.candidates);
          msg.filtered = (msg.filtered || []).concat(beforeArr.filter((c) => !survived.has(c)));
        }

        node.status({ fill: 'blue', shape: 'dot', text: `${before}→${msg.candidates.length} (${ms.toFixed(1)}ms)` });
        send(msg);
        done();
      } catch (e) {
        node.status({ fill: 'red', shape: 'ring', text: e.message });
        done(e);
      }
    });
  }
  RED.nodes.registerType(type, Node);
}

module.exports = { getEngine, registerAdmin, makeOperatorNode, parseConfig };
