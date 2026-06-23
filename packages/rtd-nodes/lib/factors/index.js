'use strict';
// 因子注册表（移植 FactorRegistry + EngineBootstrap.defaultFactors）。
// 自动扫描本目录下的因子文件 → 新增一个因子文件即自动注册、自动出现在能力目录与下拉框。
const fs = require('node:fs');
const path = require('node:path');
const { compare } = require('../comparisons');

class FactorRegistry {
  constructor() { this.factors = new Map(); }

  register(factor) {
    if (this.factors.has(factor.key)) throw new Error('因子 key 重复注册: ' + factor.key);
    this.factors.set(factor.key, factor);
  }

  get(key) {
    const f = this.factors.get(key);
    if (!f) throw new Error('未注册的因子: ' + key);
    return f;
  }

  has(key) { return this.factors.has(key); }
  all() { return [...this.factors.values()]; }

  /** 谓词：因子可自定义 asPredicate，否则用通用比较器比较 compute 结果。 */
  test(key, c, ctx, op, value) {
    const f = this.get(key);
    if (typeof f.asPredicate === 'function') return f.asPredicate(c, ctx, op, value);
    return compare(f.compute(c, ctx), op, value);
  }

  /** 人类可读解释：因子可自定义 explain，否则 key=value。 */
  explain(key, c, ctx) {
    const f = this.get(key);
    if (typeof f.explain === 'function') return f.explain(c, ctx);
    return `${key}=${f.compute(c, ctx)}`;
  }
}

function loadDefaultFactors() {
  const reg = new FactorRegistry();
  for (const file of fs.readdirSync(__dirname)) {
    if (file === 'index.js' || !file.endsWith('.js')) continue;
    const factor = require(path.join(__dirname, file));
    if (factor && factor.key && typeof factor.compute === 'function') reg.register(factor);
  }
  return reg;
}

module.exports = { FactorRegistry, loadDefaultFactors };
