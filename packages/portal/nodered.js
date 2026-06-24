'use strict';
// 门户 ↔ Node-RED 打通：把一条规则(rtd_rule 的 pipeline) 生成为该规则【专属】的 Node-RED flow（tab），
// 并能从 Node-RED 把可视化编辑后的 flow 回读为 pipeline。解决「门户规则」与「Node-RED flow」两套存储割裂。

const NR = process.env.NODE_RED_URL || 'http://localhost:1880';

const OP2TYPE = {
  GET_LOT_DATA: 'rtd-get-lot-data', GET_DATA: 'rtd-get-data', DERIVE: 'rtd-derive',
  FILTER: 'rtd-filter', GROUP: 'rtd-group', SORT: 'rtd-sort', SELECT: 'rtd-select', ACTION: 'rtd-action',
};
const TYPE2OP = Object.fromEntries(Object.entries(OP2TYPE).map(([k, v]) => [v, k]));
TYPE2OP['rtd-get-cst'] = 'GET_DATA'; // Get Cst/EQP 是 GET_DATA 的便捷形态
TYPE2OP['rtd-get-eqp'] = 'GET_DATA';
const PRESETS_BY_TYPE = require('node-red-contrib-rtd').presets.byType; // 预置节点 → 展开为通用算子

const tabIdFor = (ruleId) => 'rtdrule_' + String(ruleId).replace(/[^a-zA-Z0-9]/g, '_');

async function getFlows() {
  let r;
  try { r = await fetch(NR + '/flows'); } catch { throw new Error(`无法连接 Node-RED (${NR})，请确认其已启动`); }
  if (!r.ok) throw new Error('读取 Node-RED flows 失败: ' + r.status);
  const j = await r.json();
  return Array.isArray(j) ? j : (j.flows || []); // 兼容 v1 数组 / v2 {flows}
}

async function setFlows(arr) {
  const r = await fetch(NR + '/flows', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', 'Node-RED-Deployment-Type': 'full' },
    body: JSON.stringify(arr),
  });
  if (!r.ok) throw new Error('部署到 Node-RED 失败: ' + r.status);
  return r.json().catch(() => ({}));
}

// pipeline(原始节点 [{op, ...fields}]) → Node-RED flow 节点（tab + http-in + mes-in + 各算子 + result + response）
function genNodes(tabId, ruleId, pipeline) {
  const nodes = [{ id: tabId, type: 'tab', label: ruleId, info: `rtd-rule:${ruleId}` }];
  const idOf = (s) => `${tabId}_${s}`;
  const httpIn = idOf('in'); const mesIn = idOf('mes'); const resId = idOf('res'); const respId = idOf('resp');
  const opIds = pipeline.map((_, i) => idOf('op' + i));
  let x = 150; let y = 80; const step = 64;

  nodes.push({ id: httpIn, type: 'http in', z: tabId, name: '', url: `/rule/${ruleId}/dispatch/:eqpId`, method: 'post', upload: false, x, y, wires: [[mesIn]] }); y += step;
  nodes.push({ id: mesIn, type: 'rtd-mes-in', z: tabId, name: '', eqpId: '', product: '', x, y, wires: [[opIds[0] || resId]] }); y += step;
  pipeline.forEach((node, i) => {
    const type = OP2TYPE[node.op];
    if (!type) return;
    const next = opIds[i + 1] || resId;
    if (node.op === 'GET_LOT_DATA') {
      nodes.push({ id: opIds[i], type, z: tabId, name: '', conn: node.conn || 'main', sql: node.sql || '', x, y, wires: [[next]] });
    } else {
      const { op, ...cfg } = node;
      nodes.push({ id: opIds[i], type, z: tabId, name: '', cfg: JSON.stringify(cfg), x, y, wires: [[next]] });
    }
    y += step;
  });
  nodes.push({ id: resId, type: 'rtd-result', z: tabId, name: '', ruleId, persist: false, x, y, wires: [[respId]] }); y += step;
  nodes.push({ id: respId, type: 'http response', z: tabId, name: '', statusCode: '', headers: {}, x: x + 200, y: y - step, wires: [] });
  return nodes;
}

// 打开该规则的流程图（SiView slide 35「按需为该规则打开编辑器」；只显示这一条规则）。
//   默认：若 Node-RED 已存在该规则流程图，直接打开（保留你在画布上的改动），不重建；
//   force=true：从 DB 规则【重建】流程图（整体替换，重置为规则当前管道）。
async function deployRuleFlow(ruleId, pipeline, opts = {}) {
  const tabId = tabIdFor(ruleId);
  if (!opts.force) {
    const flows = await getFlows();
    if (flows.some((n) => n.id === tabId && n.type === 'tab')) {
      return { flowId: tabId, url: `${NR}/#flow/${tabId}`, existing: true };
    }
  }
  await setFlows(genNodes(tabId, ruleId, pipeline));
  return { flowId: tabId, url: `${NR}/#flow/${tabId}`, existing: false };
}

// 从 Node-RED 回读该规则 flow → pipeline（沿 mes-in 的连线依次收集算子节点的 cfg）
async function readRuleFlow(ruleId) {
  const tabId = tabIdFor(ruleId);
  const flows = await getFlows();
  const nodes = flows.filter((n) => n.z === tabId);
  if (nodes.length === 0) return null;
  const byId = new Map(nodes.map((n) => [n.id, n]));
  let cur = nodes.find((n) => n.type === 'rtd-mes-in');
  const pipeline = [];
  const seen = new Set();
  while (cur && !seen.has(cur.id)) {
    seen.add(cur.id);
    const preset = PRESETS_BY_TYPE[cur.type];
    if (preset) {
      preset.ops.forEach((o) => pipeline.push({ op: o.op, ...o.config })); // 预置展开为通用算子
    } else if (TYPE2OP[cur.type]) {
      if (cur.type === 'rtd-get-lot-data') {
        pipeline.push({ op: 'GET_LOT_DATA', conn: cur.conn || 'main', sql: cur.sql });
      } else {
        let cfg = {};
        try { cfg = cur.cfg ? JSON.parse(cur.cfg) : {}; } catch { /* 保留空配置 */ }
        pipeline.push({ op: TYPE2OP[cur.type], ...cfg });
      }
    }
    const next = cur.wires && cur.wires[0] && cur.wires[0][0];
    cur = next ? byId.get(next) : null;
  }
  return pipeline;
}

module.exports = { deployRuleFlow, readRuleFlow, tabIdFor, NR };
