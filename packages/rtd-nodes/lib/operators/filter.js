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
    return meta('FILTER', '过滤',
      '硬过滤(剔除)+软过滤(打标)。条件可用因子(factor)或属性(attr)；支持嵌套规则组 anyOf(OR)/allOf(AND) 做跨字段布尔组合', [
        list('rules', '规则列表', false, rule, '顶层多条=AND；每条可为叶子(factor/attr)或组(anyOf/allOf)'),
      ]);
  },
  // 递归判定一条规则（叶子 或 anyOf/allOf 组）是否满足
  _eval(rule, c, ctx) {
    if (Array.isArray(rule.anyOf)) return rule.anyOf.some((r) => this._eval(r, c, ctx));
    if (Array.isArray(rule.allOf)) return rule.allOf.every((r) => this._eval(r, c, ctx));
    const op = rule.op || '==';
    const value = ('value' in rule) ? rule.value : true;
    return rule.attr
      ? compare(c.attr(rule.attr), op, value)            // 按候选属性
      : ctx.factors.test(rule.factor, c, ctx, op, value); // 按注册因子
  },
  apply(input, config, ctx) {
    const rules = config.rules || [];
    const labelOf = (r) => r.factor || r.attr || (r.anyOf ? 'anyOf' : r.allOf ? 'allOf' : 'rule');
    const out = [];
    for (const c of input) {
      let keep = true;
      for (const rule of rules) {                  // 顶层多条 = AND
        const satisfied = this._eval(rule, c, ctx);
        const mode = (rule.mode || 'hard').toLowerCase();
        if (mode === 'hard') {
          if (!satisfied) { c.tag('FILTERED:' + labelOf(rule)); keep = false; break; }
        } else if (!satisfied && rule.tag != null) {
          c.tag(String(rule.tag));
        }
      }
      if (keep) out.push(c);
    }
    return out;
  },
};
