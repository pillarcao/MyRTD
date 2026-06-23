'use strict';
// 算子注册表（移植 OperatorRegistry + EngineBootstrap.defaultOperators）。
// 内置 7 算子，按 op 查找。

class OperatorRegistry {
  constructor() { this.operators = new Map(); }
  register(op) {
    if (this.operators.has(op.op)) throw new Error('算子重复注册: ' + op.op);
    this.operators.set(op.op, op);
  }
  get(op) {
    const o = this.operators.get(op);
    if (!o) throw new Error('未注册的算子: ' + op);
    return o;
  }
  has(op) { return this.operators.has(op); }
  all() { return [...this.operators.values()]; }
}

function loadDefaultOperators() {
  const reg = new OperatorRegistry();
  // 顺序对应 What-Next 模板：取候选→计算→过滤→分组→排序→选取→动作
  // get-lot-data 是 LIST 的"选库+SQL"变体数据源
  for (const f of ['list', 'get-lot-data', 'get-data', 'derive', 'filter', 'group', 'sort', 'select', 'action']) {
    reg.register(require('./' + f));
  }
  return reg;
}

module.exports = { OperatorRegistry, loadDefaultOperators };
