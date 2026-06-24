'use strict';
// Filter 谓词用的通用比较器（移植 engine/factor/Comparisons.java）。
// 归一化：true↔1、false↔0、"true"/"false"↔1/0，数值统一为 number，
// 使因子以 1/0 表达的布尔语义能与规则里的 true/false 等价比较。

function normalize(o) {
  if (typeof o === 'boolean') return o ? 1 : 0;
  if (typeof o === 'number') return o;
  if (typeof o === 'string') {
    const t = o.trim();
    if (/^true$/i.test(t)) return 1;
    if (/^false$/i.test(t)) return 0;
  }
  return o;
}

function asDouble(o) {
  if (typeof o === 'number') return o;
  if (typeof o === 'boolean') return o ? 1 : 0;
  if (typeof o === 'string') {
    const n = Number(o.trim());
    if (!Number.isNaN(n)) return n;
  }
  throw new Error('无法转为数值进行比较: ' + o);
}

function compare(actual, op, expected) {
  switch (op) {
    case '==': return normalize(actual) === normalize(expected);
    case '!=': return normalize(actual) !== normalize(expected);
    case '<':  return asDouble(actual) <  asDouble(expected);
    case '<=': return asDouble(actual) <= asDouble(expected);
    case '>':  return asDouble(actual) >  asDouble(expected);
    case '>=': return asDouble(actual) >= asDouble(expected);
    case 'IN':                 return toArr(expected).some((v) => normalize(actual) === normalize(v));
    case 'NOT IN': case 'NOT_IN': return !toArr(expected).some((v) => normalize(actual) === normalize(v));
    default: throw new Error('不支持的比较算子: ' + op);
  }
}

// 值规整为数组：支持 ["MI","AI"] 或 "MI,AI"
function toArr(v) {
  if (Array.isArray(v)) return v;
  if (typeof v === 'string') return v.split(',').map((s) => s.trim());
  return [v];
}

module.exports = { compare, normalize, asDouble };
