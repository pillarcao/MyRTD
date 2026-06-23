'use strict';
// 算子参数规格（移植 operator/ParamSpec.java + ParamType）。
// 配置 UI 据此动态生成表单，校验器据此核对参数。

const ParamType = {
  STRING: 'STRING', NUMBER: 'NUMBER', BOOLEAN: 'BOOLEAN',
  ENUM: 'ENUM', LIST: 'LIST', OBJECT: 'OBJECT', FACTOR_REF: 'FACTOR_REF',
};

const scalar = (name, label, type, required, defaultValue, description) =>
  ({ name, label, type, required: !!required, defaultValue: defaultValue ?? null, enumValues: [], itemSpec: null, fields: [], description });

const enumOf = (name, label, required, defaultValue, enumValues, description) =>
  ({ name, label, type: ParamType.ENUM, required: !!required, defaultValue: defaultValue ?? null, enumValues, itemSpec: null, fields: [], description });

const list = (name, label, required, itemSpec, description) =>
  ({ name, label, type: ParamType.LIST, required: !!required, defaultValue: null, enumValues: [], itemSpec, fields: [], description });

const object = (name, label, required, fields, description) =>
  ({ name, label, type: ParamType.OBJECT, required: !!required, defaultValue: null, enumValues: [], itemSpec: null, fields, description });

const meta = (op, label, description, params) => ({ op, label, description, params });

module.exports = { ParamType, scalar, enumOf, list, object, meta };
