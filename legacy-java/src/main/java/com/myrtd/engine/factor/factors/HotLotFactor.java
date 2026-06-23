package com.myrtd.engine.factor.factors;

import com.myrtd.engine.Candidate;
import com.myrtd.engine.DispatchContext;
import com.myrtd.engine.factor.Factor;
import com.myrtd.engine.factor.FactorCategory;
import com.myrtd.engine.factor.FactorMeta;
import com.myrtd.engine.factor.ValueType;

/**
 * 急单/热批因子（rule-model.md §2.8）。急单=1，普通=0。
 * 既可作高权重打分项，也可作 Filter（仅派急单时）。
 */
public class HotLotFactor implements Factor {

    @Override
    public String key() {
        return "hot_lot";
    }

    @Override
    public FactorMeta describe() {
        return FactorMeta.of("hot_lot", "急单",
                "是否急单/热批（急单=1，普通=0）；可作高权重打分项或仅派急单的 Filter",
                FactorCategory.优先级, ValueType.BOOLEAN, true, "FILTER", "SORT");
    }

    @Override
    public Object compute(Candidate c, DispatchContext ctx) {
        Object hot = c.attr("hot_lot");
        boolean isHot = Boolean.TRUE.equals(hot)
                || (hot instanceof Number n && n.doubleValue() != 0)
                || "true".equalsIgnoreCase(String.valueOf(hot));
        return isHot ? 1 : 0;
    }

    @Override
    public String explain(Candidate c, DispatchContext ctx) {
        return "hot_lot=" + (((Number) compute(c, ctx)).intValue() == 1 ? "急单🔥" : "普通");
    }
}
