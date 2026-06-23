'use strict';
// 光罩匹配（需求光罩是否已装载于当前设备）。移植 MaskMatchFactor.java。
module.exports = {
  key: 'mask_match',
  meta: {
    key: 'mask_match', label: '光罩匹配',
    description: '所需光罩是否已装载于当前设备（匹配=1，需换罩=0）；可作软 Filter 打标或 Sort 键避免换罩',
    category: '资源', valueType: 'BOOLEAN', higherIsBetter: true,
    usableBy: ['FILTER', 'SORT', 'GROUP'],
  },
  compute(c, ctx) {
    const required = c.attr('required_reticle');
    if (required == null) return 1;
    const eq = ctx.state.equipment(ctx.equipmentId);
    const mounted = eq ? eq.mounted_reticles : null;
    return Array.isArray(mounted) && mounted.includes(required) ? 1 : 0;
  },
  explain(c, ctx) {
    const matched = this.compute(c, ctx) === 1;
    return `mask_match=${matched ? '匹配' : '需换罩(unmatched)'} required=${c.attr('required_reticle')}`;
  },
};
