package com.myrtd.engine.operator.impl;

import com.myrtd.engine.Candidate;
import com.myrtd.engine.DispatchContext;
import com.myrtd.engine.operator.Operator;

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
