package com.myrtd.engine.operator.impl;

import com.myrtd.engine.Candidate;
import com.myrtd.engine.DispatchContext;
import com.myrtd.engine.operator.Operator;
import com.myrtd.engine.operator.OperatorMeta;
import com.myrtd.engine.operator.ParamSpec;
import com.myrtd.engine.operator.ParamType;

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
    public OperatorMeta describe() {
        ParamSpec key = ParamSpec.object("", "排序键", false, List.of(
                ParamSpec.scalar("factor", "因子", ParamType.FACTOR_REF, true, null, "从因子目录选择"),
                ParamSpec.enumOf("dir", "方向", false, "asc", List.of("asc", "desc"), "升序/降序"),
                ParamSpec.scalar("order", "优先级", ParamType.NUMBER, false, 0, "多键排序的先后，越小越先")
        ), "一个排序键");
        ParamSpec term = ParamSpec.object("", "打分项", false, List.of(
                ParamSpec.scalar("factor", "因子", ParamType.FACTOR_REF, true, null, "从因子目录选择"),
                ParamSpec.scalar("weight", "权重", ParamType.NUMBER, false, 1, "该因子的权重"),
                ParamSpec.scalar("invert", "取反", ParamType.BOOLEAN, false, false, "true=值越小越优先")
        ), "一个加权打分项");
        return new OperatorMeta("SORT", "排序",
                "两种模式：keys=多级排序键；weighted=加权打分降序", List.of(
                ParamSpec.enumOf("mode", "模式", false, "keys", List.of("keys", "weighted"), "排序模式"),
                ParamSpec.list("keys", "排序键列表", false, key, "mode=keys 时使用"),
                ParamSpec.list("score", "打分项列表", false, term, "mode=weighted 时使用")
        ));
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
