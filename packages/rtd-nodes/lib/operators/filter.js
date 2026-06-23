'use strict';
// FILTER 算子：硬过滤（剔除）+ 软过滤（打标）。移植 FilterOp.java。
const { ParamType, scalar, enumOf, list, object, meta } = require('./paramspec');

module.exports = {
  op: 'FILTER',
  describe() {
    const rule = object('', '过滤规则', true, [
      scalar('factor', '因子', ParamType.FACTOR_REF, true, null, '从因子目录选择'),
      enumOf('mode', '模式', false, 'hard', ['hard', 'soft'], 'hard=不满足即剔除；soft=保留并打标'),
      enumOf('op', '比较', false, '==', ['==', '!=', '<', '<=', '>', '>='], '比较算子'),
      scalar('value', '阈值', ParamType.STRING, false, true, '比较的目标值，默认 true'),
      scalar('tag', '标签', ParamType.STRING, false, null, 'soft 模式下不满足时打的标签，如 UNMATCHED'),
    ], '一条期望条件');
    return meta('FILTER', '过滤', '硬过滤（剔除）+ 软过滤（打标分区）', [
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
        const satisfied = ctx.factors.test(rule.factor, c, ctx, op, value);
        const mode = rule.mode || 'hard';
        if (mode.toLowerCase() === 'hard') {
          if (!satisfied) { c.tag('FILTERED:' + rule.factor); keep = false; break; }
        } else if (!satisfied && rule.tag != null) {
          c.tag(String(rule.tag));
        }
      }
      if (keep) out.push(c);
    }
    return out;
  },
};
