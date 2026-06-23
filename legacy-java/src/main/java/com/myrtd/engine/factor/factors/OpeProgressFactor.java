package com.myrtd.engine.factor.factors;

import com.myrtd.engine.Candidate;
import com.myrtd.engine.DispatchContext;
import com.myrtd.engine.factor.Factor;
import com.myrtd.engine.factor.FactorCategory;
import com.myrtd.engine.factor.FactorMeta;
import com.myrtd.engine.factor.ValueType;

/**
 * 工序进度因子。读 lot 的 {@code ope_progress}（数值，越大越靠近完工——对应旧 MES 选货码 'S' 滞后/进度，DESC）。
 * 排序用 desc 使进度高（更应尽快推完）的批次排前。
 */
public class OpeProgressFactor implements Factor {

    @Override
    public String key() {
        return "ope_progress";
    }

    @Override
    public Object compute(Candidate c, DispatchContext ctx) {
        Object v = c.attr("ope_progress");
        if (v instanceof Number n) return n.doubleValue();
        try { return Double.parseDouble(String.valueOf(v).trim()); } catch (Exception e) { return 0.0; }
    }

    @Override
    public String explain(Candidate c, DispatchContext ctx) {
        return String.format("ope_progress=%.0f (越大越靠近完工)", ((Number) compute(c, ctx)).doubleValue());
    }

    @Override
    public FactorMeta describe() {
        return FactorMeta.of("ope_progress", "工序进度",
                "工序进度/完成度，越大越应尽快推完（对应旧 MES 选货码 S）；排序用 desc",
                FactorCategory.产能, ValueType.NUMBER, true, "FILTER", "SORT");
    }
}
