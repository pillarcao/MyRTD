'use strict';
// DERIVE 算子：为每个候选计算指定因子并缓存。移植 DeriveOp.java。
const { ParamType, scalar, list, meta } = require('./paramspec');

module.exports = {
  op: 'DERIVE',
  describe() {
    return meta('DERIVE', '计算因子',
      '为每个候选计算指定因子并缓存，供下游 Filter/Sort/Group 复用', [
        list('factors', '因子列表', true,
          scalar('', '因子', ParamType.FACTOR_REF, true, null, '从因子目录选择'),
          '要预先计算的因子 key 列表'),
      ]);
  },
  apply(input, config, ctx) {
    const keys = config.factors || [];
    for (const c of input) {
      for (const key of keys) {
        c.putFactor(key, ctx.factors.get(key).compute(c, ctx));
      }
    }
    return input;
  },
};
