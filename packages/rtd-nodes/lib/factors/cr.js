'use strict';
// Critical Ratio（关键比，越小越紧急）。移植 CriticalRatioFactor.java。
module.exports = {
  key: 'cr',
  meta: {
    key: 'cr', label: '关键比(CR)',
    description: 'Critical Ratio = 剩余时间/剩余工作量；越小越紧急（<1 可能延误），排序/打分中越小越优先',
    category: '交期', valueType: 'NUMBER', higherIsBetter: false,
    usableBy: ['FILTER', 'SORT'],
  },
  compute(c) {
    const v = c.attr('cr');
    return typeof v === 'number' ? v : 1.0;
  },
  explain(c) {
    const cr = this.compute(c);
    return `cr=${cr.toFixed(2)} (${cr < 1.0 ? '已紧张' : '充裕'}, 越小越急)`;
  },
};
