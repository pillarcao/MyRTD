package com.myrtd.engine.factor.factors;

import com.myrtd.engine.Candidate;
import com.myrtd.engine.DispatchContext;
import com.myrtd.engine.factor.Factor;

/**
 * Critical Ratio（关键比）因子。CR = 剩余时间 / 剩余工作量。
 * CR 越小越紧急（&lt;1 已可能延误）。在加权打分中通常 invert（小=高优先）。
 * POC 直接取 lot 上预算好的 cr 值。
 */
public class CriticalRatioFactor implements Factor {

    @Override
    public String key() {
        return "cr";
    }

    @Override
    public Object compute(Candidate c, DispatchContext ctx) {
        Object cr = c.attr("cr");
        return cr instanceof Number n ? n.doubleValue() : 1.0;
    }

    @Override
    public String explain(Candidate c, DispatchContext ctx) {
        double cr = ((Number) compute(c, ctx)).doubleValue();
        String level = cr < 1.0 ? "已紧张" : "充裕";
        return String.format("cr=%.2f (%s, 越小越急)", cr, level);
    }
}
