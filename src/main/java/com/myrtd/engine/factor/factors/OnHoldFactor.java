package com.myrtd.engine.factor.factors;

import com.myrtd.engine.Candidate;
import com.myrtd.engine.DispatchContext;
import com.myrtd.engine.factor.Factor;
import com.myrtd.engine.factor.FactorCategory;
import com.myrtd.engine.factor.FactorMeta;
import com.myrtd.engine.factor.ValueType;

/**
 * 扣留(HOLD)因子（对应 WaferView：因质量/工程被冻结的批次不可派）。
 * 读候选属性 {@code on_hold}（1/true=被扣留）。作硬 Filter：{@code on_hold == false}。
 */
public class OnHoldFactor implements Factor {

    @Override
    public String key() {
        return "on_hold";
    }

    @Override
    public Object compute(Candidate c, DispatchContext ctx) {
        Object h = c.attr("on_hold");
        boolean held = Boolean.TRUE.equals(h)
                || (h instanceof Number n && n.doubleValue() != 0)
                || "true".equalsIgnoreCase(String.valueOf(h)) || "Y".equalsIgnoreCase(String.valueOf(h));
        return held ? 1 : 0;
    }

    @Override
    public String explain(Candidate c, DispatchContext ctx) {
        return "on_hold=" + (((Number) compute(c, ctx)).intValue() == 1 ? "被扣留(HOLD)" : "正常");
    }

    @Override
    public FactorMeta describe() {
        return FactorMeta.of("on_hold", "扣留(HOLD)",
                "批次是否被 HOLD 冻结（WaferView）；硬过滤 == false 以排除被扣留批次",
                FactorCategory.能力, ValueType.BOOLEAN, false, "FILTER", "SORT");
    }
}
