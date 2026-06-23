'use strict';
// SiView 式预置节点（Data Process, blue）：预配置好的「算子序列」，拖来即用。
// 每个预置 = 一小段 mini-pipeline（先 DERIVE 所需因子，再 SORT/FILTER），自包含。
// 映射到现有因子；新增预置 = 在此加一条。
// 注：预置在 Node-RED 里是便捷节点；写回规则时会展开为通用算子（DERIVE/SORT/FILTER）。

const PRESETS = [
  // ---- SiView sorts ----
  {
    type: 'rtd-sort-fifo', label: '排序: FIFO', icon: 'font-awesome/fa-sort-amount-desc',
    desc: '按进站时间(FIFO)排序，等待越久越前', factor: 'fifo_time',
    ops: [
      { op: 'DERIVE', config: { factors: ['fifo_time'] } },
      { op: 'SORT', config: { mode: 'keys', keys: [{ factor: 'fifo_time', dir: 'desc', order: 1 }] } },
    ],
  },
  {
    type: 'rtd-sort-priority', label: '排序: 优先级', icon: 'font-awesome/fa-sort-amount-asc',
    desc: '按批次优先级排序，值越小越前', factor: 'priority',
    ops: [
      { op: 'DERIVE', config: { factors: ['priority'] } },
      { op: 'SORT', config: { mode: 'keys', keys: [{ factor: 'priority', dir: 'asc', order: 1 }] } },
    ],
  },
  {
    type: 'rtd-sort-qtime', label: '排序: Q-time', icon: 'font-awesome/fa-sort-amount-desc',
    desc: '按 Q-time 紧急度排序，越近死线越前', factor: 'q_time_urgency',
    ops: [
      { op: 'DERIVE', config: { factors: ['q_time_urgency'] } },
      { op: 'SORT', config: { mode: 'keys', keys: [{ factor: 'q_time_urgency', dir: 'desc', order: 1 }] } },
    ],
  },
  // ---- SiView filters ----
  {
    type: 'rtd-filter-entity-inhibit', label: '过滤: 禁投设备', icon: 'font-awesome/fa-filter',
    desc: '剔除该产品在本设备上禁投的候选', factor: 'prod_eqp_inhibited',
    ops: [
      { op: 'DERIVE', config: { factors: ['prod_eqp_inhibited'] } },
      { op: 'FILTER', config: { rules: [{ factor: 'prod_eqp_inhibited', op: '==', value: false, mode: 'hard' }] } },
    ],
  },
  {
    type: 'rtd-filter-no-reticle', label: '过滤: 无光罩', icon: 'font-awesome/fa-filter',
    desc: '剔除所需光罩未装载于本设备的候选', factor: 'mask_match',
    ops: [
      { op: 'DERIVE', config: { factors: ['mask_match'] } },
      { op: 'FILTER', config: { rules: [{ factor: 'mask_match', op: '==', value: true, mode: 'hard' }] } },
    ],
  },
  {
    type: 'rtd-filter-on-hold', label: '过滤: HOLD', icon: 'font-awesome/fa-filter',
    desc: '剔除被 HOLD 扣留的候选', factor: 'on_hold',
    ops: [
      { op: 'DERIVE', config: { factors: ['on_hold'] } },
      { op: 'FILTER', config: { rules: [{ factor: 'on_hold', op: '==', value: false, mode: 'hard' }] } },
    ],
  },
  {
    type: 'rtd-filter-recipe', label: '过滤: recipe不合格', icon: 'font-awesome/fa-filter',
    desc: '剔除 recipe 不在设备认证内的候选', factor: 'recipe_qualified',
    ops: [
      { op: 'DERIVE', config: { factors: ['recipe_qualified'] } },
      { op: 'FILTER', config: { rules: [{ factor: 'recipe_qualified', op: '==', value: true, mode: 'hard' }] } },
    ],
  },
];

const byType = Object.fromEntries(PRESETS.map((p) => [p.type, p]));

module.exports = { PRESETS, byType };
