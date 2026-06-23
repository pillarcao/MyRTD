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
const { DbRegistry } = require('./db-registry');

function createEngine(dbPath) {
  const resolved = dbPath || defaultDbPath();
  const state = new StateView(resolved);
  const factors = loadDefaultFactors();
  const operators = loadDefaultOperators();
  const interpreter = new RuleInterpreter(operators);
  const validator = new RuleValidator(operators, factors);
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
    state, factors, operators, interpreter, validator, dbRegistry,
    buildContext, dispatch, runRule, validate, catalog, persistTrace,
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

module.exports = { createEngine, parsePipeline, parseRule, presets: require('./presets') };
