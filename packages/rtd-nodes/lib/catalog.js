'use strict';
// 能力目录（移植 Catalog.java）：对外公布算子（含参数 schema）与因子（含元数据）。
// 配置 UI 的数据源、校验器的核对依据。

function buildCatalog(operators, factors) {
  return {
    operators: operators.all().map((o) => o.describe()),
    factors: factors.all().map((f) => f.meta),
  };
}

module.exports = { buildCatalog };
