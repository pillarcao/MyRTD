'use strict';
// 工序进度（越大越应尽快推完，对应旧 MES 选货码 S）。移植 OpeProgressFactor.java。
const num = (v) => { if (typeof v === 'number') return v; const n = Number(String(v).trim()); return Number.isNaN(n) ? 0.0 : n; };
module.exports = {
  key: 'ope_progress',
  meta: {
    key: 'ope_progress', label: '工序进度',
    description: '工序进度/完成度，越大越应尽快推完（对应旧 MES 选货码 S）；排序用 desc',
    category: '产能', valueType: 'NUMBER', higherIsBetter: true,
    usableBy: ['FILTER', 'SORT'],
  },
  compute(c) { return num(c.attr('ope_progress')); },
  explain(c) { return `ope_progress=${this.compute(c).toFixed(0)} (越大越靠近完工)`; },
};
