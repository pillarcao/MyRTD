'use strict';
// FILTER 算子：硬过滤（剔除）+ 软过滤（打标）。移植 FilterOp.java。
const { ParamType, scalar, enumOf, list, object, meta } = require('./paramspec');
const { compare } = require('../comparisons');

module.exports = {
  op: 'FILTER',
  describe() {
    const rule = object('', '过滤规则', true, [
      scalar('factor', '因子', ParamType.FACTOR_REF, false, null, '从因子目录选择（与 attr 二选一）'),
      scalar('attr', '候选属性', ParamType.STRING, false, null, '直接按候选属性列过滤（如 GET_DATA 丰富的列；与 factor 二选一）'),
      enumOf('mode', '模式', false, 'hard', ['hard', 'soft'], 'hard=不满足即剔除；soft=保留并打标'),
      enumOf('op', '比较', false, '==', ['==', '!=', '<', '<=', '>', '>=', 'IN', 'NOT IN'], '比较算子；IN/NOT IN 的 value 用数组或逗号串'),
      scalar('value', '阈值', ParamType.STRING, false, true, '比较目标值，默认 true；IN/NOT IN 用 ["MI","AI"] 或 "MI,AI"'),
      scalar('tag', '标签', ParamType.STRING, false, null, 'soft 模式下不满足时打的标签，如 UNMATCHED'),
    ], '一条期望条件（factor 或 attr）');
    return meta('FILTER', '过滤', '硬过滤（剔除）+ 软过滤（打标）。条件可用注册因子(factor)或候选属性(attr)', [
      list('rules', '规则列表', false, rule, '过滤规则集合'),
    ]);
  },
  apply(input, config, ctx) {
    const rules = config.rules || [];
    const out = [];
    for (const c of input) {
      let keep = true;
      for (const rule of rules) {
        const op = rule.op || '==';
        const value = ('value' in rule) ? rule.value : true;
        // 按候选属性(attr) 或 注册因子(factor) 判定
        const satisfied = rule.attr
          ? compare(c.attr(rule.attr), op, value)
          : ctx.factors.test(rule.factor, c, ctx, op, value);
        const mode = rule.mode || 'hard';
        if (mode.toLowerCase() === 'hard') {
          if (!satisfied) { c.tag('FILTERED:' + (rule.factor || rule.attr)); keep = false; break; }
        } else if (!satisfied && rule.tag != null) {
          c.tag(String(rule.tag));
        }
      }
      if (keep) out.push(c);
    }
    return out;
  },
};
