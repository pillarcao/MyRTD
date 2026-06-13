package com.myrtd.engine.operator.impl;

import com.myrtd.engine.Candidate;
import com.myrtd.engine.DispatchContext;
import com.myrtd.engine.operator.Operator;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * SORT 算子，两种模式（rule-model.md §2.2 / §6.1）：
 * <ul>
 *   <li><b>keys</b>（默认）：多级排序键 {@code keys: [ {factor, dir, order} ]}。</li>
 *   <li><b>weighted</b>：加权打分 {@code score: [ {factor, weight, invert} ]}，按综合分降序。</li>
 * </ul>
 * 排序后写入名次（rank，从 1 起）。
 */
public class SortOp implements Operator {

    @Override
    public String op() {
        return "SORT";
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<Candidate> apply(List<Candidate> in, Map<String, Object> config, DispatchContext ctx) {
        List<Candidate> out = new ArrayList<>(in);
        String mode = (String) config.getOrDefault("mode", "keys");

        if ("weighted".equalsIgnoreCase(mode)) {
            List<Map<String, Object>> score = (List<Map<String, Object>>) config.getOrDefault("score", List.of());
            for (Candidate c : out) {
                double s = 0;
                for (Map<String, Object> term : score) {
                    double w = toDouble(term.getOrDefault("weight", 1));
                    double v = toDouble(c.factor((String) term.get("factor")));
                    boolean invert = Boolean.TRUE.equals(term.get("invert"));
                    s += w * (invert ? -v : v);
                }
                c.putFactor("_score", s);
            }
            out.sort(Comparator.comparingDouble((Candidate c) -> toDouble(c.factor("_score"))).reversed());
        } else {
            List<Map<String, Object>> keys = (List<Map<String, Object>>) config.getOrDefault("keys", List.of());
            keys = new ArrayList<>(keys);
            keys.sort(Comparator.comparingInt(k -> ((Number) k.getOrDefault("order", 0)).intValue()));
            Comparator<Candidate> cmp = null;
            for (Map<String, Object> key : keys) {
                String factor = (String) key.get("factor");
                boolean desc = "desc".equalsIgnoreCase((String) key.getOrDefault("dir", "asc"));
                Comparator<Candidate> kc = Comparator.comparingDouble(c -> toDouble(c.factor(factor)));
                if (desc) kc = kc.reversed();
                cmp = (cmp == null) ? kc : cmp.thenComparing(kc);
            }
            if (cmp != null) out.sort(cmp);
        }

        for (int i = 0; i < out.size(); i++) {
            out.get(i).rank(i + 1);
        }
        return out;
    }

    private static double toDouble(Object o) {
        if (o instanceof Number n) return n.doubleValue();
        if (o instanceof Boolean b) return b ? 1 : 0;
        if (o instanceof String s) { try { return Double.parseDouble(s.trim()); } catch (Exception ignore) {} }
        return 0;
    }
}
