package com.myrtd.engine.operator.impl;

import com.myrtd.engine.Candidate;
import com.myrtd.engine.DispatchContext;
import com.myrtd.engine.factor.Factor;
import com.myrtd.engine.operator.Operator;

import java.util.List;
import java.util.Map;

/**
 * DERIVE 算子：为每个候选计算指定因子并缓存到 factorValues，供下游 Filter/Sort/Group 复用。
 * config: {@code { factors: ["cr","q_time_urgency", ...] }}
 */
public class DeriveOp implements Operator {

    @Override
    public String op() {
        return "DERIVE";
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<Candidate> apply(List<Candidate> in, Map<String, Object> config, DispatchContext ctx) {
        List<String> factorKeys = (List<String>) config.getOrDefault("factors", List.of());
        for (Candidate c : in) {
            for (String key : factorKeys) {
                Factor f = ctx.factors().get(key);
                c.putFactor(key, f.compute(c, ctx));
            }
        }
        return in;
    }
}
