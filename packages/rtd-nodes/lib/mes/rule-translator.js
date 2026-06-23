'use strict';
// WaferView 原生选货码(DEQP.LOT_SEL_RULE1..4) → 一条 RTD 规则。移植 WaferViewRuleTranslator.java。
// 旧 MES tx13A 选货 = 按 lot_sel_rule1..4 依次作排序键，与 RTD SORT 多键一一对应。

const MAP = {
  F: { factor: 'fifo_time', dir: 'desc' },
  P: { factor: 'priority', dir: 'asc' },
  S: { factor: 'ope_progress', dir: 'desc' },
  Q: { factor: 'q_time_urgency', dir: 'desc' },
  R: { factor: 'setup_cost', dir: 'asc' },
  E: { factor: 'cr', dir: 'asc' },
  // C(CMP)/T(Tool2Tool) 无直接因子，兜底 FIFO
};

function translate(ruleId, ruleCodes, warnings) {
  const sortKeys = [];
  const factorsUsed = new Set();
  let order = 1;
  for (const code of ruleCodes || []) {
    if (!code || !String(code).trim()) continue;
    const c = String(code).trim()[0].toUpperCase();
    let k = MAP[c];
    if (!k) {
      if (warnings) warnings.push(`选货码 '${c}' 暂无对应因子，已用 FIFO 兜底（可在 RTD 配置界面细化）`);
      k = { factor: 'fifo_time', dir: 'desc' };
    }
    sortKeys.push({ factor: k.factor, dir: k.dir, order: order++ });
    factorsUsed.add(k.factor);
  }
  // 兜底键 FIFO（对应 tx13A 基础 sort_dttm）+ mask_match 供追溯/软过滤
  sortKeys.push({ factor: 'fifo_time', dir: 'desc', order });
  factorsUsed.add('fifo_time');
  factorsUsed.add('mask_match');

  return {
    id: ruleId,
    pipeline: [
      { op: 'LIST', config: { wipStates: ['WAITING'] } },
      { op: 'DERIVE', config: { factors: [...factorsUsed] } },
      { op: 'SORT', config: { mode: 'keys', keys: sortKeys } },
      { op: 'SELECT', config: { mode: 'TOP_N', n: 5 } },
      { op: 'ACTION', config: { type: 'RECOMMEND' } },
    ],
  };
}

module.exports = { translate };
