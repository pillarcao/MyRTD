'use strict';
// MES 适配器注册表（移植 MesRegistry.java）。接入新 MES = 加一个适配器并在此注册。
const { WaferViewAdapter } = require('./waferview');
const { MesStateView } = require('./stateview');

function createMesRegistry(db) {
  const adapters = new Map();
  for (const a of [new WaferViewAdapter(db)]) adapters.set(a.product, a);
  return {
    get: (product) => adapters.get(product) || null,
    products: () => [...adapters.keys()].sort(),
  };
}

module.exports = { createMesRegistry, MesStateView };
