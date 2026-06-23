'use strict';
// FIFO 等待时长（分钟，越久越优先）。移植 FifoTimeFactor.java。
module.exports = {
  key: 'fifo_time',
  meta: {
    key: 'fifo_time', label: 'FIFO等待',
    description: 'lot 进站后的等待时长（分钟）；越久越优先，常作排序兜底键打破僵局',
    category: '公平', valueType: 'NUMBER', higherIsBetter: true,
    usableBy: ['SORT'],
  },
  compute(c, ctx) {
    const arrived = c.attr('fifo_time');
    if (typeof arrived !== 'number') return 0.0;
    return Math.max(0, (ctx.now - arrived) / 60000.0);
  },
  explain(c, ctx) { return `fifo_wait=${this.compute(c, ctx).toFixed(0)}min`; },
};
