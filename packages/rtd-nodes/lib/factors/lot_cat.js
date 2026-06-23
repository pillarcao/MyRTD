'use strict';
// 批次类别/产品族 LOGIC/MEMORY/ANALOG/RF。移植 LotCatFactor.java。
module.exports = {
  key: 'lot_cat',
  meta: {
    key: 'lot_cat', label: '批次类别',
    description: '批次类别/产品族 LOGIC/MEMORY/ANALOG/RF；常用于 Filter 按产品族限定或 Group 分批',
    category: '资源', valueType: 'STRING', higherIsBetter: null,
    usableBy: ['FILTER', 'DERIVE', 'GROUP'],
  },
  compute(c) { const v = c.attr('lot_cat'); return v == null ? '' : String(v); },
};
