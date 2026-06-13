package com.myrtd.engine.operator.impl;

import com.myrtd.engine.Candidate;
import com.myrtd.engine.DispatchContext;
import com.myrtd.engine.factor.Factor;
import com.myrtd.engine.operator.Operator;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * FILTER 算子：硬过滤（剔除）+ 软过滤（打标分区）。
 * config: {@code { rules: [ { factor, mode: hard|soft, op, value, tag } ] }}
 *
 * <p>每条规则表达一个"期望条件"：
 * <ul>
 *   <li><b>hard</b>：不满足条件的候选被剔除（出废品/不可行）。</li>
 *   <li><b>soft</b>：保留全部，但给不满足条件的候选打 {@code tag}（如 UNMATCHED），交 Sort 处理。</li>
 * </ul>
 * 未显式给 op/value 时，默认条件为 "== true"（因子真值）。
 */
public class FilterOp implements Operator {

    @Override
    public String op() {
        return "FILTER";
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<Candidate> apply(List<Candidate> in, Map<String, Object> config, DispatchContext ctx) {
        List<Map<String, Object>> rules = (List<Map<String, Object>>) config.getOrDefault("rules", List.of());
        List<Candidate> out = new ArrayList<>(in.size());

        for (Candidate c : in) {
            boolean keep = true;
            for (Map<String, Object> rule : rules) {
                Factor factor = ctx.factors().get((String) rule.get("factor"));
                String cmp = (String) rule.getOrDefault("op", "==");
                Object value = rule.getOrDefault("value", Boolean.TRUE);
                boolean satisfied = factor.asPredicate(c, ctx, cmp, value);

                String mode = (String) rule.getOrDefault("mode", "hard");
                if ("hard".equalsIgnoreCase(mode)) {
                    if (!satisfied) { keep = false; break; }   // 硬：不满足即剔除
                } else { // soft
                    if (!satisfied) {
                        Object tag = rule.get("tag");
                        if (tag != null) c.tag(String.valueOf(tag));
                    }
                }
            }
            if (keep) out.add(c);
        }
        return out;
    }
}
