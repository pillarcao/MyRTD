'use strict';
// 批次优先级（越小越优先，对应旧 MES 选货码 P）。移植 PriorityFactor.java。
const num = (v, dft) => { if (typeof v === 'number') return v; const n = Number(String(v).trim()); return Number.isNaN(n) ? dft : n; };
module.exports = {
  key: 'priority',
  meta: {
    key: 'priority', label: '批次优先级',
    description: '批次优先级数值，越小越优先（对应旧 MES 选货码 P / DLOT.PRIORITY）；排序用 asc',
    category: '优先级', valueType: 'NUMBER', higherIsBetter: false,
    usableBy: ['FILTER', 'SORT'],
  },
  compute(c) { return num(c.attr('priority'), 9.0); },
  explain(c) { return `priority=${this.compute(c).toFixed(0)} (越小越优先)`; },
};
