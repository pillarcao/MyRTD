package com.myrtd.engine.factor.factors;

import com.myrtd.engine.Candidate;
import com.myrtd.engine.DispatchContext;
import com.myrtd.engine.factor.Factor;
import com.myrtd.engine.factor.FactorCategory;
import com.myrtd.engine.factor.FactorMeta;
import com.myrtd.engine.factor.ValueType;

/**
 * WIP 上限压力因子（rule-model.md §6.1，CONWIP/WIP 上限）。
 * 本站/下游 WIP 接近软上限时返回正压力值，用于抑制投入（加权打分中 invert）。
 *
 * <p>POC 简化：按当前工序区 WIP 与软上限计算压力。
 */
public class WipCapPressureFactor implements Factor {

    private final String area;
    private final int softCap;

    public WipCapPressureFactor(String area, int softCap) {
        this.area = area;
        this.softCap = Math.max(1, softCap);
    }

    @Override
    public String key() {
        return "wip_cap_pressure";
    }

    @Override
    public FactorMeta describe() {
        return FactorMeta.of("wip_cap_pressure", "WIP上限压力",
                "本站/下游 WIP 超过软上限的压力（CONWIP/WIP 上限）；值越大越应抑制投入，打分中通常 invert",
                FactorCategory.产能, ValueType.NUMBER, false, "SORT");
    }

    @Override
    public Object compute(Candidate c, DispatchContext ctx) {
        int wip = ctx.state().wipCount(area);
        return (double) Math.max(0, wip - softCap);
    }

    @Override
    public String explain(Candidate c, DispatchContext ctx) {
        double p = ((Number) compute(c, ctx)).doubleValue();
        return String.format("wip_cap_pressure=%.0f (区%s, 软上限%d)", p, area, softCap);
    }
}
