'use strict';
// 批次用途类型 PRODUCTION/ENGINEERING/QUAL/MONITOR。移植 LotTypeFactor.java。
module.exports = {
  key: 'lot_type',
  meta: {
    key: 'lot_type', label: '批次用途',
    description: '批次用途类型 PRODUCTION/ENGINEERING/QUAL/MONITOR；常用于 Filter 排除工程/监控片或仅派量产',
    category: '优先级', valueType: 'STRING', higherIsBetter: null,
    usableBy: ['FILTER', 'DERIVE', 'GROUP'],
  },
  compute(c) { const t = c.attr('lot_type'); return t == null ? '' : String(t); },
};
