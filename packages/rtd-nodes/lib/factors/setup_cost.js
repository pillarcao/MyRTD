'use strict';
// 换型成本（需换罩则计成本，否则 0）。移植 SetupCostFactor.java。
const CHANGE_COST = 30.0;
module.exports = {
  key: 'setup_cost',
  meta: {
    key: 'setup_cost', label: '换型成本',
    description: '需换罩的换型代价（一致=0，需换罩=changeCost）；排序/打分中越小越优先',
    category: '换型', valueType: 'NUMBER', higherIsBetter: false,
    usableBy: ['SORT'],
  },
  compute(c, ctx) {
    const required = c.attr('required_reticle');
    if (required == null) return 0.0;
    const eq = ctx.state.equipment(ctx.equipmentId);
    const mounted = eq ? eq.mounted_reticles : null;
    return Array.isArray(mounted) && mounted.includes(required) ? 0.0 : CHANGE_COST;
  },
  explain(c, ctx) {
    const cost = this.compute(c, ctx);
    return `setup_cost=${cost.toFixed(0)} (${cost === 0 ? '无需换罩' : '需换罩'})`;
  },
};
