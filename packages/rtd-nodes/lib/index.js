'use strict';
// 引擎门面：装配状态视图 + 因子/算子注册表 + 解释器 + 校验器，提供派工/试跑/目录/校验。
// Node-RED 节点与门户共用此 lib。

const crypto = require('node:crypto');
const path = require('node:path');
const { StateView, defaultDbPath } = require('./db');
const { loadDefaultFactors } = require('./factors');
const { loadDefaultOperators } = require('./operators');
const { RuleInterpreter } = require('./interpreter');
const { RuleValidator } = require('./validator');
const { buildCatalog } = require('./catalog');
const { parseRule, parsePipeline } = require('./rule');
const { lookupRuleId, loadRuleRow } = require('./routing');
const { createMesRegistry, MesStateView } = require('./mes');
const { DbRegistry } = require('./db-registry');

function createEngine(dbPath) {
  const resolved = dbPath || defaultDbPath();
  const state = new StateView(resolved);
  const factors = loadDefaultFactors();
  const operators = loadDefaultOperators();
  const interpreter = new RuleInterpreter(operators);
  const validator = new RuleValidator(operators, factors);
  const mes = createMesRegistry(state.raw());
  const dbRegistry = new DbRegistry(resolved, path.join(path.dirname(resolved), 'connections.json'));

  /** 构建决策上下文（area 由设备记录推导，仅作普通属性，不用于路由）。 */
  function buildContext(equipmentId, now) {
    const eq = state.equipment(equipmentId);
    return { equipmentId, area: eq ? eq.area : null, now: now || Date.now(), factors, state, dbRegistry };
  }

  /** 按设备路由派工：查绑定 → 取规则 → 执行。返回 decision（含 trace）。 */
  async function dispatch(equipmentId, opts = {}) {
    const ruleId = lookupRuleId(state.raw(), equipmentId, opts.functionCode || 'WHAT_NEXT');
    if (!ruleId) throw new Error(`设备 ${equipmentId} 未绑定规则（eqp_rule 无生效绑定）`);
    return runRule(ruleId, equipmentId, opts);
  }

  /** 在指定设备上试跑某条规则（Run Rules）。 */
  async function runRule(ruleId, equipmentId, opts = {}) {
    const row = loadRuleRow(state.raw(), ruleId);
    if (!row) throw new Error('规则不存在: ' + ruleId);
    const rule = parseRule(row);
    const ctx = buildContext(equipmentId, opts.now);
    const decisionId = opts.decisionId || crypto.randomUUID();
    return interpreter.evaluate(rule, ctx, decisionId);
  }

  /** 校验一段 pipeline（JSON 字符串或原始节点数组）。统一规范化为 {op, config}。 */
  function validate(pipeline) {
    return validator.validate(parsePipeline(pipeline));
  }

  function catalog() { return buildCatalog(operators, factors); }

  // ---- MES 接入（按设备路由：仍用 eqp_rule 绑定优先，回退 MES 原生翻译） ----

  /** 用某 MES 产品的快照建立决策上下文（候选/设备来自适配器）。 */
  function buildMesContext(product, equipmentId, now) {
    const adapter = mes.get(product);
    if (!adapter) throw new Error('未接入的 MES 产品: ' + product);
    const eq = adapter.loadEquipment(equipmentId);
    if (!eq) throw new Error(`MES(${product}) 中无设备 ${equipmentId}`);
    const candidates = adapter.loadCandidates(equipmentId);
    const mesState = new MesStateView(candidates, eq);
    return { equipmentId, area: eq.area, now: now || Date.now(), factors, state: mesState, dbRegistry, _mesCandidateCount: candidates.length };
  }

  /** 经某 MES 适配器派工：绑定规则优先，无则回退该 MES 原生选货规则翻译。 */
  async function dispatchViaMes(product, equipmentId, opts = {}) {
    const ctx = buildMesContext(product, equipmentId, opts.now);
    let rule;
    const ruleId = lookupRuleId(state.raw(), equipmentId, opts.functionCode || 'WHAT_NEXT');
    if (ruleId) {
      const row = loadRuleRow(state.raw(), ruleId);
      rule = parseRule(row);
    } else {
      rule = mes.get(product).translateNativeRule(equipmentId);
      if (!rule) throw new Error(`设备 ${equipmentId} 无绑定规则且 MES 无原生选货规则`);
    }
    return interpreter.evaluate(rule, ctx, opts.decisionId || crypto.randomUUID());
  }

  /** 预览：MES 原生选货规则 → 翻译后的 RTD 规则（供门户展示）。 */
  function mesPreview(product, equipmentId) {
    const adapter = mes.get(product);
    if (!adapter) throw new Error('未接入的 MES 产品: ' + product);
    return adapter.translateNativeRuleVerbose(equipmentId);
  }

  function persistTrace(decision) {
    const t = decision.trace;
    const chosen = decision.candidates[0] ? decision.candidates[0].lotId : null;
    state.raw().prepare(
      `INSERT OR REPLACE INTO decision_trace
         (decision_id, eq_id, rule_id, ts, steps_json, candidates_json, chosen_lot_id)
       VALUES (?,?,?,?,?,?,?)`,
    ).run(t.decisionId, t.equipmentId, t.ruleId, new Date(t.ts).toISOString(),
      JSON.stringify(t.steps), JSON.stringify(t.candidates), chosen);
    return chosen;
  }

  return {
    state, factors, operators, interpreter, validator, mes, dbRegistry,
    buildContext, dispatch, runRule, validate, catalog, persistTrace,
    buildMesContext, dispatchViaMes, mesPreview,
    mesProducts: () => mes.products(),
    // 数据库连接管理（Get Lot Data 选择的命名连接）
    connections: () => dbRegistry.list(),
    saveConnection: (name, desc) => dbRegistry.save(name, desc),
    removeConnection: (name) => dbRegistry.remove(name),
    testConnection: (name) => dbRegistry.test(name),
    reloadConnections: () => dbRegistry.reload(),
    lookupRuleId: (eqpId, fc) => lookupRuleId(state.raw(), eqpId, fc),
    close: () => { state.close(); dbRegistry.close(); },
  };
}

module.exports = { createEngine, parsePipeline, parseRule };
