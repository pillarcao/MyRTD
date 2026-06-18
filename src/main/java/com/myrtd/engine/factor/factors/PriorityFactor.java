package com.myrtd.engine.factor.factors;

import com.myrtd.engine.Candidate;
import com.myrtd.engine.DispatchContext;
import com.myrtd.engine.factor.Factor;
import com.myrtd.engine.factor.FactorCategory;
import com.myrtd.engine.factor.FactorMeta;
import com.myrtd.engine.factor.ValueType;

/**
 * 批次优先级因子。读 lot 的 {@code priority}（数值，越小越优先——对应旧 MES DLOT.PRIORITY，选货码 'P'）。
 * 排序/打分中按升序（asc）使高优先（小值）排前。
 */
public class PriorityFactor implements Factor {

    @Override
    public String key() {
        return "priority";
    }

    @Override
    public Object compute(Candidate c, DispatchContext ctx) {
        Object p = c.attr("priority");
        if (p instanceof Number n) return n.doubleValue();
        try { return Double.parseDouble(String.valueOf(p).trim()); } catch (Exception e) { return 9.0; }
    }

    @Override
    public String explain(Candidate c, DispatchContext ctx) {
        return String.format("priority=%.0f (越小越优先)", ((Number) compute(c, ctx)).doubleValue());
    }

    @Override
    public FactorMeta describe() {
        return FactorMeta.of("priority", "批次优先级",
                "批次优先级数值，越小越优先（对应旧 MES 选货码 P / DLOT.PRIORITY）；排序用 asc",
                FactorCategory.优先级, ValueType.NUMBER, false, "FILTER", "SORT");
    }
}
