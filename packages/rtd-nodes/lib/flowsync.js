'use strict';
// Node-RED → rtd_rule 自动写回：每次部署后，把带 rtd-rule 标记的 flow(tab) 回读为 pipeline，
// 与库中规则比对，有变化则写回（version+1，回草稿）。解决「Node-RED 改完要手动同步」。

const OP2TYPE = {
  LIST: 'rtd-list', GET_LOT_DATA: 'rtd-get-lot-data', DERIVE: 'rtd-derive', FILTER: 'rtd-filter',
  GROUP: 'rtd-group', SORT: 'rtd-sort', SELECT: 'rtd-select', ACTION: 'rtd-action',
};
const TYPE2OP = Object.fromEntries(Object.entries(OP2TYPE).map(([k, v]) => [v, k]));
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
  let cur = nodes.find((n) => n.type === 'rtd-mes-in');
  const pipeline = [];
  const seen = new Set();
  while (cur && !seen.has(cur.id)) {
    seen.add(cur.id);
    if (TYPE2OP[cur.type]) {
      if (cur.type === 'rtd-get-lot-data') {
        pipeline.push({ op: 'GET_LOT_DATA', conn: cur.conn || 'main', sql: cur.sql });
      } else {
        let cfg = {};
        try { cfg = cur.cfg ? JSON.parse(cur.cfg) : {}; } catch { /* 空配置 */ }
        pipeline.push({ op: TYPE2OP[cur.type], ...cfg });
      }
    }
    const next = cur.wires && cur.wires[0] && cur.wires[0][0];
    cur = next ? byId.get(next) : null;
  }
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

  for (const tab of flows.filter((n) => n.type === 'tab' && typeof n.info === 'string' && n.info.startsWith(MARKER))) {
    const ruleId = (tab.info.slice(MARKER.length).trim()) || tab.label;
    const pipeline = flowToPipeline(flows, tab.id);
    if (pipeline.length === 0) continue;
    const row = db.prepare('SELECT pipeline_json, version FROM rtd_rule WHERE id = ?').get(ruleId);
    if (row) {
      let same = false;
      try { same = stable(JSON.parse(row.pipeline_json)) === stable(pipeline); } catch { /* */ }
      if (same) continue; // 无变化，跳过（含门户生成同一 pipeline 触发的部署）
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
