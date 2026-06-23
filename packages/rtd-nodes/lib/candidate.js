'use strict';
// 派工候选行（移植 engine/Candidate.java）。在 LIST→FILTER→SORT… 管道中流动并被逐级丰富。
//   attributes   —— LIST 从状态层取出的原始字段
//   factorValues —— DERIVE 计算的因子值缓存
//   tags         —— 软 Filter 打的标签（有序去重）
//   rank         —— SORT 后名次

class Candidate {
  constructor(lotId, attributes) {
    this.lotId = lotId;
    this.attributes = { ...(attributes || {}) };
    this.factorValues = {};
    this.tags = [];
    this.rank = -1;
  }

  attr(key) { return this.attributes[key]; }
  factor(key) { return this.factorValues[key]; }
  putFactor(key, value) { this.factorValues[key] = value; }

  tag(t) { if (!this.tags.includes(t)) this.tags.push(t); }
  hasTag(t) { return this.tags.includes(t); }
}

module.exports = { Candidate };
