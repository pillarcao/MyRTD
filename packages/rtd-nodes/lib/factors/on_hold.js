'use strict';
// 扣留(HOLD)（被冻结的批次不可派）。移植 OnHoldFactor.java。
const held = (v) => v === true || (typeof v === 'number' && v !== 0) || /^true$/i.test(String(v)) || /^Y$/i.test(String(v));
module.exports = {
  key: 'on_hold',
  meta: {
    key: 'on_hold', label: '扣留(HOLD)',
    description: '批次是否被 HOLD 冻结（WaferView）；硬过滤 == false 以排除被扣留批次',
    category: '能力', valueType: 'BOOLEAN', higherIsBetter: false,
    usableBy: ['FILTER', 'SORT'],
  },
  compute(c) { return held(c.attr('on_hold')) ? 1 : 0; },
  explain(c) { return 'on_hold=' + (this.compute(c) === 1 ? '被扣留(HOLD)' : '正常'); },
};
