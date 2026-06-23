'use strict';
// ACTION 算子：RECOMMEND（人工确认，安全默认）/ AUTO（自动派 Top-1）。移植 ActionOp.java。
const { ParamType, scalar, enumOf, object, meta } = require('./paramspec');

module.exports = {
  op: 'ACTION',
  describe() {
    const auto = object('auto', '自动派工选项', false, [
      scalar('enabled', '启用', ParamType.BOOLEAN, false, false, '是否启用自动派工'),
      scalar('confidenceGuard', '置信守护', ParamType.BOOLEAN, false, false, 'Top-1/Top-2 分差过小时降级人工'),
      scalar('reserveResources', '资源预留', ParamType.BOOLEAN, false, false, '自动模式下预留光罩/物料防抢占'),
    ], 'AUTO 模式的细化选项');
    return meta('ACTION', '动作',
      '决策后动作：RECOMMEND=仅给排序建议（人工确认，安全默认）；AUTO=自动派工 Top-1', [
        enumOf('type', '动作类型', false, 'RECOMMEND', ['RECOMMEND', 'AUTO'], '推荐 or 自动派工'),
        auto,
      ]);
  },
  apply(input, config, _ctx) {
    const type = config.type || 'RECOMMEND';
    if (type.toLowerCase() === 'auto' && input.length > 0) {
      const auto = config.auto || {};
      input[0].tag(auto.confidenceGuard === true ? 'AUTO_DISPATCH_GUARDED' : 'AUTO_DISPATCH');
      // TODO: confidenceGuard 比较 Top-1/Top-2 _score 分差降级；reserveResources 预留；回写 MES 由下游执行
    }
    return input;
  },
};
