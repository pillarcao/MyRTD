'use strict';
// SORT 算子：多级排序键 / 加权打分。移植 SortOp.java。
const { ParamType, scalar, enumOf, list, object, meta } = require('./paramspec');

const toDouble = (o) => {
  if (typeof o === 'number') return o;
  if (typeof o === 'boolean') return o ? 1 : 0;
  if (typeof o === 'string') { const n = Number(o.trim()); if (!Number.isNaN(n)) return n; }
  return 0;
};

module.exports = {
  op: 'SORT',
  describe() {
    const key = object('', '排序键', false, [
      scalar('factor', '因子', ParamType.FACTOR_REF, false, null, '从因子目录选择（与 attr 二选一）'),
      scalar('attr', '候选属性', ParamType.STRING, false, null, '按候选属性排序（如 GET_DATA 丰富的列；与 factor 二选一）'),
      enumOf('dir', '方向', false, 'asc', ['asc', 'desc'], '升序/降序'),
      scalar('order', '优先级', ParamType.NUMBER, false, 0, '多键排序的先后，越小越先'),
    ], '一个排序键（factor 或 attr）');
    const term = object('', '打分项', false, [
      scalar('factor', '因子', ParamType.FACTOR_REF, false, null, '从因子目录选择（与 attr 二选一）'),
      scalar('attr', '候选属性', ParamType.STRING, false, null, '按候选属性打分（与 factor 二选一）'),
      scalar('weight', '权重', ParamType.NUMBER, false, 1, '该因子的权重'),
      scalar('invert', '取反', ParamType.BOOLEAN, false, false, 'true=值越小越优先'),
    ], '一个加权打分项');
    return meta('SORT', '排序', '两种模式：keys=多级排序键；weighted=加权打分降序', [
      enumOf('mode', '模式', false, 'keys', ['keys', 'weighted'], '排序模式'),
      list('keys', '排序键列表', false, key, 'mode=keys 时使用'),
      list('score', '打分项列表', false, term, 'mode=weighted 时使用'),
    ]);
  },
  apply(input, config, _ctx) {
    const out = [...input];
    const mode = config.mode || 'keys';
    // 取值：attr 读候选属性，否则读 DERIVE 缓存的因子值
    const val = (c, k) => toDouble(k.attr ? c.attr(k.attr) : c.factor(k.factor));

    if (mode.toLowerCase() === 'weighted') {
      const score = config.score || [];
      for (const c of out) {
        let s = 0;
        for (const term of score) {
          const w = toDouble(term.weight ?? 1);
          const v = val(c, term);
          s += w * (term.invert === true ? -v : v);
        }
        c.putFactor('_score', s);
      }
      out.sort((a, b) => toDouble(b.factor('_score')) - toDouble(a.factor('_score')));
    } else {
      const keys = [...(config.keys || [])].sort((a, b) => (a.order ?? 0) - (b.order ?? 0));
      out.sort((a, b) => {
        for (const k of keys) {
          const desc = String(k.dir || 'asc').toLowerCase() === 'desc';
          const av = val(a, k);
          const bv = val(b, k);
          if (av !== bv) return desc ? bv - av : av - bv;
        }
        return 0;
      });
    }

    out.forEach((c, i) => { c.rank = i + 1; });
    return out;
  },
};
