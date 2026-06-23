'use strict';
// WIP 上限压力（本站/下游 WIP 超软上限的压力）。移植 WipCapPressureFactor.java。
// POC 默认目标区/软上限（与原 EngineBootstrap 一致：PHOTO, 50）。
const AREA = 'PHOTO';
const SOFT_CAP = 50;
module.exports = {
  key: 'wip_cap_pressure',
  meta: {
    key: 'wip_cap_pressure', label: 'WIP上限压力',
    description: '本站/下游 WIP 超过软上限的压力（CONWIP/WIP 上限）；值越大越应抑制投入，打分中通常 invert',
    category: '产能', valueType: 'NUMBER', higherIsBetter: false,
    usableBy: ['SORT'],
  },
  compute(c, ctx) {
    const wip = ctx.state.wipCount(AREA);
    return Math.max(0, wip - SOFT_CAP);
  },
  explain(c, ctx) {
    return `wip_cap_pressure=${this.compute(c, ctx).toFixed(0)} (区${AREA}, 软上限${SOFT_CAP})`;
  },
};
