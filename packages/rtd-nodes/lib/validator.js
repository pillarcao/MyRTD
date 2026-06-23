'use strict';
// 规则校验器（移植 RuleValidator.java）：对照自描述目录核对 pipeline，让"配错的规则配不进去"。

const MISSING = Symbol('missing');

class RuleValidator {
  constructor(operators, factors) { this.operators = operators; this.factors = factors; }

  validate(pipeline) {
    const errors = [];
    const warnings = [];

    if (!pipeline || pipeline.length === 0) {
      errors.push('管道为空：至少需要一个算子步骤（建议从 LIST 取候选开始）。');
      return { valid: false, errors, warnings };
    }

    pipeline.forEach((step, i) => {
      const where = `第${i + 1}步`;
      const op = step.op;
      if (!op) { errors.push(where + '缺少算子类型(op)。'); return; }
      if (!this.operators.has(op)) {
        errors.push(`${where}算子未注册: ${op}（可用: ${this.operators.all().map((o) => o.op).join(',')}）。`);
        return;
      }
      const meta = this.operators.get(op).describe();
      const config = step.config || {};
      for (const spec of meta.params) {
        const val = Object.prototype.hasOwnProperty.call(config, spec.name) ? config[spec.name] : MISSING;
        this._validateParam(spec, val, `${where} ${op}.${spec.name}`, errors);
      }
    });

    if (pipeline[0].op !== 'LIST' && pipeline[0].op !== 'GET_LOT_DATA') {
      warnings.push(`管道首步通常应为取数算子（LIST / GET_LOT_DATA）。当前首步为 ${pipeline[0].op}。`);
    }
    const last = pipeline[pipeline.length - 1].op;
    if (last !== 'ACTION' && last !== 'SELECT') {
      warnings.push(`管道通常以 SELECT/ACTION 收口。当前末步为 ${last}。`);
    }

    return { valid: errors.length === 0, errors, warnings };
  }

  _validateParam(spec, value, path, errors) {
    const present = value !== MISSING && value != null;
    if (!present) { if (spec.required) errors.push(path + ' 为必填项，缺失。'); return; }

    switch (spec.type) {
      case 'ENUM':
        if (!spec.enumValues.includes(String(value))) {
          errors.push(`${path} 取值非法: ${value}（合法: ${spec.enumValues.join(',')}）。`);
        }
        break;
      case 'FACTOR_REF':
        if (!this.factors.has(String(value))) {
          errors.push(`${path} 引用了未注册的因子: ${value}（可用见 /rtd/catalog）。`);
        }
        break;
      case 'NUMBER':
        if (typeof value !== 'number' && Number.isNaN(Number(String(value)))) {
          errors.push(`${path} 应为数字，实际: ${value}`);
        }
        break;
      case 'BOOLEAN':
        if (typeof value !== 'boolean' && !/^true$/i.test(String(value)) && !/^false$/i.test(String(value))) {
          errors.push(`${path} 应为布尔值(true/false)，实际: ${value}`);
        }
        break;
      case 'LIST': {
        if (!Array.isArray(value)) { errors.push(`${path} 应为数组，实际: ${value}`); break; }
        if (!spec.itemSpec) break;
        value.forEach((item, k) => this._validateParam(spec.itemSpec, item, `${path}[${k}]`, errors));
        break;
      }
      case 'OBJECT': {
        if (typeof value !== 'object' || Array.isArray(value)) { errors.push(`${path} 应为对象，实际: ${value}`); break; }
        for (const field of spec.fields) {
          const v = Object.prototype.hasOwnProperty.call(value, field.name) ? value[field.name] : MISSING;
          this._validateParam(field, v, `${path}.${field.name}`, errors);
        }
        break;
      }
      default: break; // STRING 任意标量
    }
  }
}

module.exports = { RuleValidator };
