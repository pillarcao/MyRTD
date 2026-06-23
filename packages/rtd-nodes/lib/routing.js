'use strict';
// 设备↔规则路由（按设备，不走 area）。查 eqp_rule 绑定表定位规则。

/** 查某设备生效的规则 id。取 enabled 且 effective_time<=now 的最新一条。 */
function lookupRuleId(db, eqpId, functionCode = 'WHAT_NEXT', nowIso) {
  const now = nowIso || new Date().toISOString().replace('T', ' ').slice(0, 19);
  const row = db.prepare(
    `SELECT rule_id FROM eqp_rule
       WHERE eqp_id = ? AND function_code = ? AND enabled = 1 AND effective_time <= ?
       ORDER BY effective_time DESC LIMIT 1`,
  ).get(eqpId, functionCode, now);
  return row ? row.rule_id : null;
}

/** 读规则行（含 pipeline_json）。 */
function loadRuleRow(db, ruleId) {
  return db.prepare('SELECT * FROM rtd_rule WHERE id = ?').get(ruleId) || null;
}

module.exports = { lookupRuleId, loadRuleRow };
