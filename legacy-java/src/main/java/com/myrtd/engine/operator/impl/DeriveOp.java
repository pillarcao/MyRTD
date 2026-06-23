package com.myrtd.engine.operator.impl;

import com.myrtd.engine.Candidate;
import com.myrtd.engine.DispatchContext;
import com.myrtd.engine.factor.Factor;
import com.myrtd.engine.operator.Operator;
import com.myrtd.engine.operator.OperatorMeta;
import com.myrtd.engine.operator.ParamSpec;
import com.myrtd.engine.operator.ParamType;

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
    public OperatorMeta describe() {
        return new OperatorMeta("DERIVE", "计算因子",
                "为每个候选计算指定因子并缓存，供下游 Filter/Sort/Group 复用", List.of(
                ParamSpec.list("factors", "因子列表", true,
                        ParamSpec.scalar("", "因子", ParamType.FACTOR_REF, true, null, "从因子目录选择"),
                        "要预先计算的因子 key 列表")
        ));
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
