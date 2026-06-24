'use strict';
// Node-RED → rtd_rule 自动写回：每次部署后，把带 rtd-rule 标记的 flow(tab) 回读为 pipeline，
// 与库中规则比对，有变化则写回（version+1，回草稿）。解决「Node-RED 改完要手动同步」。

const OP2TYPE = {
  GET_LOT_DATA: 'rtd-get-lot-data', GET_DATA: 'rtd-get-data', DERIVE: 'rtd-derive',
  FILTER: 'rtd-filter', GROUP: 'rtd-group', SORT: 'rtd-sort', SELECT: 'rtd-select', ACTION: 'rtd-action',
};
const TYPE2OP = Object.fromEntries(Object.entries(OP2TYPE).map(([k, v]) => [v, k]));
TYPE2OP['rtd-get-cst'] = 'GET_DATA'; // Get Cst/EQP 是 GET_DATA 的便捷形态
TYPE2OP['rtd-get-eqp'] = 'GET_DATA';
const PRESETS_BY_TYPE = require('./presets').byType; // 预置节点 → 展开为通用算子
const MARKER = 'rtd-rule:';

const nowIso = () => new Date().toISOString().replace('T', ' ').slice(0, 19);

// 稳定序列化（递归按键排序），用于"是否变化"比对，避免键序差异造成误判
function stable(v) {
  if (Array.isArray(v)) return '[' + v.map(stable).join(',') + ']';
  if (v && typeof v === 'object') {
    return '{' + Object.keys(v).sort().map((k) => JSON.stringify(k) + ':' + stable(v[k])).join(',') + '}';
  }
  return JSON.stringify(v);
}

// 沿 rtd-mes-in 的连线依次收集算子节点 cfg → pipeline（原始节点 [{op, ...cfg}]）
function flowToPipeline(flows, tabId) {
  const nodes = flows.filter((n) => n.z === tabId);
  if (nodes.length === 0) return [];
  const byId = new Map(nodes.map((n) => [n.id, n]));
  const pipeline = [];
  const seen = new Set();

  const emit = (n) => {
    const preset = PRESETS_BY_TYPE[n.type];
    if (preset) { preset.ops.forEach((o) => pipeline.push({ op: o.op, ...o.config })); return; } // 预置展开为通用算子
    if (!TYPE2OP[n.type]) return;
    if (n.type === 'rtd-get-lot-data') pipeline.push({ op: 'GET_LOT_DATA', conn: n.conn || 'main', sql: n.sql });
    else { let cfg = {}; try { cfg = n.cfg ? JSON.parse(n.cfg) : {}; } catch { /* */ } pipeline.push({ op: TYPE2OP[n.type], ...cfg }); }
  };

  // 起点：优先 rtd-mes-in；否则取「无入边」的节点（http-in 或链首），兜底任意 op 节点
  let cur = nodes.find((n) => n.type === 'rtd-mes-in');
  if (!cur) {
    const targeted = new Set();
    nodes.forEach((n) => (n.wires || []).forEach((w) => (w || []).forEach((id) => targeted.add(id))));
    cur = nodes.find((n) => !targeted.has(n.id)) || nodes.find((n) => TYPE2OP[n.type]);
  }

  while (cur && !seen.has(cur.id)) {
    seen.add(cur.id);
    emit(cur);
    const next = cur.wires && cur.wires[0] && cur.wires[0][0];
    cur = next ? byId.get(next) : null;
  }

  // 健壮性：若链式遍历漏掉了画布上的 op 节点（断线/分支），按 y 位置补齐，保证不丢算子
  const missed = nodes.filter((n) => (TYPE2OP[n.type] || PRESETS_BY_TYPE[n.type]) && !seen.has(n.id)).sort((a, b) => (a.y || 0) - (b.y || 0));
  missed.forEach((n) => { seen.add(n.id); emit(n); });

  return pipeline;
}

// 扫描已部署 flows，把每个 rtd-rule tab 同步回 rtd_rule（仅在内容变化时）。
// flowsArr 由 flows:started 事件的 {config:{flows}} 传入；缺省时回退 getFlows()。
function syncDeployedFlows(RED, engine, flowsArr) {
  let flows = flowsArr;
  if (!Array.isArray(flows)) {
    try { const c = RED.nodes.getFlows(); flows = c && c.flows ? c.flows : c; } catch { /* */ }
  }
  if (!Array.isArray(flows)) return;
  const db = engine.state.raw();

  const tabs = flows.filter((n) => n.type === 'tab' && typeof n.info === 'string' && n.info.startsWith(MARKER));
  if (tabs.length === 0) {
    RED.log.info('[rtd] 部署后未发现带 rtd-rule 标记的规则 flow（无可写回的规则）');
    return;
  }
  for (const tab of tabs) {
    const ruleId = (tab.info.slice(MARKER.length).trim()) || tab.label;
    const pipeline = flowToPipeline(flows, tab.id);
    if (pipeline.length === 0) {
      RED.log.warn(`[rtd] flow「${ruleId}」未能重建出算子（检查 rtd-mes-in 起点与连线是否成链），跳过写回`);
      continue;
    }
    const row = db.prepare('SELECT pipeline_json, version FROM rtd_rule WHERE id = ?').get(ruleId);
    if (row) {
      let same = false;
      try { same = stable(JSON.parse(row.pipeline_json)) === stable(pipeline); } catch { /* */ }
      if (same) { RED.log.info(`[rtd] flow「${ruleId}」内容无变化，跳过写回`); continue; }
      db.prepare('UPDATE rtd_rule SET pipeline_json=?, version=version+1, status=?, updated_at=? WHERE id=?')
        .run(JSON.stringify(pipeline), 'DRAFT', nowIso(), ruleId);
      RED.log.info(`[rtd] flow「${ruleId}」已自动同步回规则 (v${row.version + 1})`);
    } else {
      db.prepare('INSERT INTO rtd_rule (id,name,trigger_type,pipeline_json,version,status,enabled,updated_at) VALUES (?,?,?,?,?,?,?,?)')
        .run(ruleId, ruleId, 'EQUIPMENT_IDLE', JSON.stringify(pipeline), 1, 'DRAFT', 1, nowIso());
      RED.log.info(`[rtd] 新 flow「${ruleId}」已自动登记为规则`);
    }
  }
}

module.exports = { syncDeployedFlows, flowToPipeline };
