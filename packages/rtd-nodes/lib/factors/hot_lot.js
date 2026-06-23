'use strict';
// 急单/热批（急单=1）。移植 HotLotFactor.java。
const isTrue = (v) => v === true || (typeof v === 'number' && v !== 0) || /^true$/i.test(String(v));
module.exports = {
  key: 'hot_lot',
  meta: {
    key: 'hot_lot', label: '急单',
    description: '是否急单/热批（急单=1，普通=0）；可作高权重打分项或仅派急单的 Filter',
    category: '优先级', valueType: 'BOOLEAN', higherIsBetter: true,
    usableBy: ['FILTER', 'SORT'],
  },
  compute(c) { return isTrue(c.attr('hot_lot')) ? 1 : 0; },
  explain(c) { return 'hot_lot=' + (this.compute(c) === 1 ? '急单🔥' : '普通'); },
};
