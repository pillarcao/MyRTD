'use strict';
// Q-time 紧急度（指数曲线：越近死线越急）。移植 QTimeUrgencyFactor.java。
const K = 3.0;
const num = (o) => (typeof o === 'number' ? o : 0);

module.exports = {
  key: 'q_time_urgency',
  meta: {
    key: 'q_time_urgency', label: 'Q-time紧急度',
    description: '临近 Q-time 死线的紧急度，指数曲线越近死线越高；值越大越应优先',
    category: '时效', valueType: 'NUMBER', higherIsBetter: true,
    usableBy: ['DERIVE', 'FILTER', 'SORT'],
  },
  compute(c) {
    const rem = num(c.attr('q_time_remaining'));
    const win = num(c.attr('q_time_window'));
    if (win <= 0) return 0.0;
    const ratio = Math.max(0, Math.min(1, rem / win));
    return Math.exp(K * (1 - ratio));
  },
  explain(c) {
    const rem = num(c.attr('q_time_remaining'));
    const win = num(c.attr('q_time_window'));
    return `q_time_urgency=${this.compute(c).toFixed(2)} (剩余${rem.toFixed(0)}/窗口${win.toFixed(0)}, 指数k=${K.toFixed(1)})`;
  },
};
