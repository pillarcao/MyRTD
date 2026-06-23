'use strict';
// 把一次 LoadRequest 的 MES 快照（候选集 + 设备）桥接为引擎 StateView，
// 使算子/因子/解释器在任意 MES 之上零改动运行。移植 MesStateView.java。

class MesStateView {
  constructor(candidates, equipment) {
    this.candidates = candidates || [];
    this.equipment_ = equipment || null;
  }

  // 候选已由适配器按该 MES 候选范围筛好，这里仅按 WIP 状态轻量过滤（按设备路由，忽略 eqpId 入参）。
  wipForEquipment(_eqpId, wipStates) {
    if (!wipStates || wipStates.length === 0) return this.candidates.slice();
    return this.candidates.filter((c) => c.wip_state == null || wipStates.includes(String(c.wip_state)));
  }

  query(q, _scope) {
    if (q && q.sql && q.sql.trim()) {
      throw new Error('MES 快照视图不支持原生 SQL；请用结构化条件或在适配器内直查 MES 库');
    }
    return this.candidates.filter((c) => (q.where || []).every((cond) => match(c[cond.column], cond.op, cond.value)));
  }

  equipment(_eqpId) {
    if (!this.equipment_) return null;
    const e = this.equipment_;
    return {
      eq_id: e.eqpId, area: e.area, state: e.state,
      mounted_reticles: e.mountedReticles || [], qual_recipes: e.qualRecipes || [],
    };
  }

  wipCount(_area) { return this.candidates.length; }
}

function match(actual, op, expected) {
  const o = (op || '=').trim().toUpperCase();
  if (o === 'IN') {
    const vals = Array.isArray(expected) ? expected : [expected];
    return vals.some((v) => String(v) === String(actual));
  }
  if (o === '!=' || o === '<>') return String(actual) !== String(expected);
  return String(actual) === String(expected);
}

module.exports = { MesStateView };
