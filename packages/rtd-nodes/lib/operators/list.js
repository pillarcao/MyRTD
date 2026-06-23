'use strict';
// LIST 算子：从状态层取候选（按设备路由）。移植 ListOp.java。
const { Candidate } = require('../candidate');
const { ParamType, scalar, enumOf, list, object, meta } = require('./paramspec');

const COLS = ['lot_id', 'area', 'cur_eqp_id', 'step', 'recipe', 'required_reticle', 'wip_state',
  'q_time_remaining', 'q_time_window', 'cr', 'hot_lot', 'kitted', 'lot_type', 'lot_cat', 'data_quality'];

const trimToNull = (o) => { if (o == null) return null; const s = String(o).trim(); return s === '' ? null : s; };

module.exports = {
  op: 'LIST',
  describe() {
    const cond = object('', '条件', false, [
      enumOf('column', '列', true, null, COLS, 'lot 表的列'),
      enumOf('op', '比较', false, '=', ['=', '!=', '<', '<=', '>', '>=', 'IN', 'LIKE'], '比较算子（IN 的值填多个）'),
      scalar('value', '值', ParamType.STRING, false, null, '比较目标值'),
    ], '一条结构化条件');
    return meta('LIST', '取候选',
      '取本设备候选集：① 默认按 cur_eqp_id+WIP状态；② 结构化条件(where)拼参数化SQL；③ 原生SQL(高级)', [
        scalar('source', '数据源', ParamType.STRING, false, 'lot', '结构化模式的表/视图，默认 lot'),
        list('wipStates', 'WIP 状态', false,
          scalar('', '状态', ParamType.STRING, false, null, 'WAITING/RUNNABLE/HOLD/RUNNING'),
          '纳入候选的 WIP 状态，默认 [WAITING, RUNNABLE]'),
        list('where', '结构化条件', false, cond, '动态条件（与 wipStates、本设备一起拼成参数化 SQL）'),
        scalar('sql', '原生 SQL(高级)', ParamType.STRING, false, null,
          '一段 SELECT，支持 :eqp / :area 占位符；填了优先于结构化。仅 SELECT、单条语句'),
      ]);
  },
  apply(_in, config, ctx) {
    const sql = trimToNull(config.sql);
    const where = config.where;
    const wipStates = config.wipStates || ['WAITING', 'RUNNABLE'];
    const scope = { equipmentId: ctx.equipmentId, area: ctx.area };

    let rows;
    if (sql) {
      rows = ctx.state.query({ sql }, scope);
    } else if (Array.isArray(where) && where.length > 0) {
      const conds = [];
      if (wipStates.length) conds.push({ column: 'wip_state', op: 'IN', value: wipStates });
      for (const c of where) conds.push({ column: c.column, op: c.op || '=', value: c.value });
      rows = ctx.state.query({ source: config.source, where: conds }, scope);
    } else {
      rows = ctx.state.wipForEquipment(ctx.equipmentId, wipStates);
    }
    return rows.map((row) => new Candidate(String(row.lot_id), row));
  },
};
