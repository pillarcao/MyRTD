'use strict';
// SELECT/LIMIT 算子：取前 N 或凑满一批。移植 SelectOp.java。
const { ParamType, scalar, enumOf, meta } = require('./paramspec');

module.exports = {
  op: 'SELECT',
  describe() {
    return meta('SELECT', '选取', '从已排序候选中选取：取前 N 或凑满一批', [
      enumOf('mode', '模式', false, 'TOP_N', ['TOP_N', 'FILL_BATCH'],
        'TOP_N=取前N（单 lot）；FILL_BATCH=凑满一批（配合 GROUP）'),
      scalar('n', '数量 N', ParamType.NUMBER, false, 5, 'TOP_N 模式取前几名'),
    ]);
  },
  apply(input, config, _ctx) {
    const mode = config.mode || 'TOP_N';
    if (mode.toLowerCase() === 'fill_batch') return input; // TODO 取最高 batch 分组截断，占位透传
    const n = Number(config.n ?? 5);
    return input.length <= n ? input : input.slice(0, n);
  },
};
