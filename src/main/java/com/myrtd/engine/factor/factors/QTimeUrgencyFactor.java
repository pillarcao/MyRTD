package com.myrtd.engine.factor.factors;

import com.myrtd.engine.Candidate;
import com.myrtd.engine.DispatchContext;
import com.myrtd.engine.factor.Factor;
import com.myrtd.engine.factor.FactorCategory;
import com.myrtd.engine.factor.FactorMeta;
import com.myrtd.engine.factor.ValueType;

/**
 * Q-time 紧急度因子（rule-model.md §6.3）。
 * 采用指数曲线：临近 Q-time 死线时紧急度陡升，确保几乎必然排前。
 *
 * <pre>
 *   remaining_ratio = q_time_remaining / q_time_window   // 1.0=刚进站, 0=死线
 *   urgency = exp( k * (1 - remaining_ratio) )
 * </pre>
 *
 * 硬死线由 Filter 独立把关（remaining&lt;=0 直接剔除），本因子只负责"越近越急"的排序信号。
 */
public class QTimeUrgencyFactor implements Factor {

    private final double k;

    public QTimeUrgencyFactor(double k) {
        this.k = k <= 0 ? 3.0 : k;
    }

    public QTimeUrgencyFactor() {
        this(3.0);
    }

    @Override
    public String key() {
        return "q_time_urgency";
    }

    @Override
    public FactorMeta describe() {
        return FactorMeta.of("q_time_urgency", "Q-time紧急度",
                "临近 Q-time 死线的紧急度，指数曲线越近死线越高；值越大越应优先",
                FactorCategory.时效, ValueType.NUMBER, true, "DERIVE", "FILTER", "SORT");
    }

    @Override
    public Object compute(Candidate c, DispatchContext ctx) {
        double remaining = num(c.attr("q_time_remaining"));
        double window = num(c.attr("q_time_window"));
        if (window <= 0) {
            return 0.0; // 无 Q-time 约束的工序
        }
        double ratio = Math.max(0.0, Math.min(1.0, remaining / window));
        return Math.exp(k * (1.0 - ratio));
    }

    @Override
    public String explain(Candidate c, DispatchContext ctx) {
        double remaining = num(c.attr("q_time_remaining"));
        double window = num(c.attr("q_time_window"));
        return String.format("q_time_urgency=%.2f (剩余%.0f/窗口%.0f, 指数k=%.1f)",
                ((Number) compute(c, ctx)).doubleValue(), remaining, window, k);
    }

    private static double num(Object o) {
        return o instanceof Number n ? n.doubleValue() : 0.0;
    }
}
