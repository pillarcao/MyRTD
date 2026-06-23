'use strict';
// GROUP/BATCH 算子：批处理设备凑批；非批处理透传。移植 GroupOp.java。
const { ParamType, scalar, object, meta } = require('./paramspec');

module.exports = {
  op: 'GROUP',
  describe() {
    const lookahead = object('lookahead', 'look-ahead 凑批', false, [
      scalar('enabled', '启用', ParamType.BOOLEAN, false, false, '是否启用前瞻等待'),
      scalar('horizonMin', '前瞻窗口(min)', ParamType.NUMBER, false, 30, '预看未来多少分钟内将到达的同类 lot'),
      scalar('waitIfBelowMin', '不足则等待', ParamType.BOOLEAN, false, true, '不足 minBatch 时是否等待'),
      scalar('qtimeGuard', 'Q-time 守护', ParamType.BOOLEAN, false, true, '等待不得使任何已在批 lot 超 Q-time 死线'),
    ], '现在开 vs 再等的权衡（Q-time 为硬上界）');
    return meta('GROUP', '分组/凑批', '批处理设备（炉管/扩散）按属性分组凑批；非批处理透传', [
      scalar('by', '分组方式', ParamType.STRING, false, 'none', 'none=非批处理透传'),
      scalar('batchBy', '凑批属性', ParamType.STRING, false, null, '按哪个候选属性分批，如 recipe'),
      scalar('minBatch', '最小批量', ParamType.NUMBER, false, null, '凑满下限'),
      scalar('maxBatch', '最大批量', ParamType.NUMBER, false, null, '批容量上限'),
      lookahead,
    ]);
  },
  apply(input, config, _ctx) {
    const batchBy = config.batchBy;
    if (batchBy == null || config.by === 'none') return input; // 非批处理，透传
    for (const c of input) c.tag('batch:' + c.attr(String(batchBy)));
    // TODO look-ahead 凑批（到料预测 + Q-time 死线守护），同 Java 版占位
    return input;
  },
};
