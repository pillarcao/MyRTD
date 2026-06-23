'use strict';
// 瓶颈喂料（下游瓶颈 WIP 低于下限时的饥饿度）。移植 BottleneckStarvingFactor.java。
// POC 默认目标区/下限（与原 EngineBootstrap 一致：PHOTO, 10）。
const BOTTLENECK_AREA = 'PHOTO';
const LOW_WATERMARK = 10;
module.exports = {
  key: 'bottleneck_starving',
  meta: {
    key: 'bottleneck_starving', label: '瓶颈喂料',
    description: "下游瓶颈站 WIP 低于缓冲下限时的饥饿度（TOC '别让瓶颈饿着'）；值越大越应喂料、越优先",
    category: '产能', valueType: 'NUMBER', higherIsBetter: true,
    usableBy: ['SORT'],
  },
  compute(c, ctx) {
    const wip = ctx.state.wipCount(BOTTLENECK_AREA);
    return Math.max(0, LOW_WATERMARK - wip);
  },
  explain(c, ctx) {
    return `bottleneck_starving=${this.compute(c, ctx).toFixed(0)} (瓶颈区${BOTTLENECK_AREA}, 下限${LOW_WATERMARK})`;
  },
};
