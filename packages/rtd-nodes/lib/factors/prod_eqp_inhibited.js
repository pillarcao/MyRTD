'use strict';
// 产品×设备禁投（WaferView DPROD_EQP_NG）。移植 ProdEqpInhibitedFactor.java。
const inhibited = (v) => v === true || (typeof v === 'number' && v !== 0) || /^true$/i.test(String(v)) || /^Y$/i.test(String(v));
module.exports = {
  key: 'prod_eqp_inhibited',
  meta: {
    key: 'prod_eqp_inhibited', label: '禁投(产品×设备)',
    description: '该产品是否禁止在本设备上跑（WaferView DPROD_EQP_NG）；硬过滤 == false',
    category: '能力', valueType: 'BOOLEAN', higherIsBetter: false,
    usableBy: ['FILTER', 'SORT'],
  },
  compute(c) { return inhibited(c.attr('prod_eqp_inhibited')) ? 1 : 0; },
  explain(c) {
    return 'prod_eqp_inhibited=' + (this.compute(c) === 1 ? '禁投(产品×设备)' : '可投') + ' prod=' + c.attr('prod_id');
  },
};
