package com.myrtd.engine.operator.impl;

import com.myrtd.engine.Candidate;
import com.myrtd.engine.DispatchContext;
import com.myrtd.engine.StateQuery;
import com.myrtd.engine.operator.Operator;
import com.myrtd.engine.operator.OperatorMeta;
import com.myrtd.engine.operator.ParamSpec;
import com.myrtd.engine.operator.ParamType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * LIST 算子：从状态层取候选集。忽略上游输入，自行取源。
 * config: {@code { source, wipStates: [...] }}
 */
public class ListOp implements Operator {

    @Override
    public String op() {
        return "LIST";
    }

    @Override
    public OperatorMeta describe() {
        List<String> cols = List.of("lot_id", "area", "step", "recipe", "required_reticle", "wip_state",
                "q_time_remaining", "q_time_window", "cr", "hot_lot", "kitted", "lot_type", "lot_cat", "data_quality");
        ParamSpec cond = ParamSpec.object("", "条件", false, List.of(
                ParamSpec.enumOf("column", "列", true, null, cols, "lot 表的列"),
                ParamSpec.enumOf("op", "比较", false, "=",
                        List.of("=", "!=", "<", "<=", ">", ">=", "IN", "LIKE"), "比较算子（IN 的值填多个）"),
                ParamSpec.scalar("value", "值", ParamType.STRING, false, null, "比较目标值")
        ), "一条结构化条件");
        return new OperatorMeta("LIST", "取候选",
                "取候选集，支持三种取数：① 默认按工序区+WIP状态；② 结构化条件(where)动态拼参数化SQL；③ 原生SQL(高级)", List.of(
                ParamSpec.scalar("source", "数据源", ParamType.STRING, false, "lot", "结构化模式的表/视图，默认 lot"),
                ParamSpec.list("wipStates", "WIP 状态", false,
                        ParamSpec.scalar("", "状态", ParamType.STRING, false, null, "WAITING/RUNNABLE/HOLD/RUNNING"),
                        "纳入候选的 WIP 状态，默认 [WAITING, RUNNABLE]"),
                ParamSpec.list("where", "结构化条件", false, cond,
                        "动态条件（与 wipStates、area 一起拼成参数化 SQL）；填了即启用动态查询"),
                ParamSpec.scalar("sql", "原生 SQL(高级)", ParamType.STRING, false, null,
                        "一段 SELECT 语句，支持 :area 占位符；填了优先于结构化。仅 SELECT、单条语句")
        ));
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<Candidate> apply(List<Candidate> in, Map<String, Object> config, DispatchContext ctx) {
        String sql = trimToNull(config.get("sql"));
        List<Map<String, Object>> whereCfg = (List<Map<String, Object>>) config.get("where");
        List<String> wipStates = (List<String>) config.getOrDefault("wipStates", List.of("WAITING", "RUNNABLE"));

        List<Map<String, Object>> rows;
        if (sql != null) {
            // 原生 SQL 模式（高级）
            rows = ctx.state().query(new StateQuery(null, null, sql), ctx.area());
        } else if (whereCfg != null && !whereCfg.isEmpty()) {
            // 结构化条件模式：wipStates + 自定义 where → 参数化查询
            List<StateQuery.Condition> conds = new ArrayList<>();
            if (!wipStates.isEmpty()) conds.add(new StateQuery.Condition("wip_state", "IN", wipStates));
            for (Map<String, Object> c : whereCfg) {
                conds.add(new StateQuery.Condition(
                        (String) c.get("column"),
                        (String) c.getOrDefault("op", "="),
                        c.get("value")));
            }
            rows = ctx.state().query(new StateQuery((String) config.get("source"), conds, null), ctx.area());
        } else {
            // 默认路径：按工序区 + WIP 状态取候选（兼容既有规则）
            rows = ctx.state().wipInArea(ctx.area(), wipStates);
        }

        List<Candidate> out = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            out.add(new Candidate(String.valueOf(row.get("lot_id")), row));
        }
        return out;
    }

    private static String trimToNull(Object o) {
        if (o == null) return null;
        String s = String.valueOf(o).trim();
        return s.isEmpty() ? null : s;
    }
}
