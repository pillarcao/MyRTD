package com.myrtd.engine.operator.impl;

import com.myrtd.engine.Candidate;
import com.myrtd.engine.DispatchContext;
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
        return new OperatorMeta("LIST", "取候选", "从状态层取候选集（忽略上游，自行取源）", List.of(
                ParamSpec.scalar("source", "数据源", ParamType.STRING, false, "area_wip", "候选来源标识"),
                ParamSpec.list("wipStates", "WIP 状态", false,
                        ParamSpec.scalar("", "状态", ParamType.STRING, false, null, "WAITING/RUNNABLE/HOLD/RUNNING"),
                        "纳入候选的 WIP 状态，默认 [WAITING, RUNNABLE]")
        ));
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<Candidate> apply(List<Candidate> in, Map<String, Object> config, DispatchContext ctx) {
        List<String> wipStates = (List<String>) config.getOrDefault("wipStates", List.of("WAITING", "RUNNABLE"));
        List<Map<String, Object>> rows = ctx.state().wipInArea(ctx.area(), wipStates);
        List<Candidate> out = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            Object lotId = row.get("lot_id");
            out.add(new Candidate(String.valueOf(lotId), row));
        }
        return out;
    }
}
