package com.myrtd.engine.factor.factors;

import com.myrtd.engine.Candidate;
import com.myrtd.engine.DispatchContext;
import com.myrtd.engine.factor.Factor;
import com.myrtd.engine.factor.FactorCategory;
import com.myrtd.engine.factor.FactorMeta;
import com.myrtd.engine.factor.ValueType;

import java.util.Collection;
import java.util.Map;

/**
 * 换型成本因子（rule-model.md §2.7）。光刻场景：所需光罩与设备当前装载不一致 → 需换罩，成本=changeCost；
 * 一致 → 0。在加权打分中 invert（成本越高越靠后）。
 */
public class SetupCostFactor implements Factor {

    private final double changeCost;

    public SetupCostFactor(double changeCost) {
        this.changeCost = changeCost <= 0 ? 30.0 : changeCost;
    }

    public SetupCostFactor() {
        this(30.0);
    }

    @Override
    public String key() {
        return "setup_cost";
    }

    @Override
    public FactorMeta describe() {
        return FactorMeta.of("setup_cost", "换型成本",
                "需换罩的换型代价（一致=0，需换罩=changeCost）；排序/打分中越小越优先",
                FactorCategory.换型, ValueType.NUMBER, false, "SORT");
    }

    @Override
    public Object compute(Candidate c, DispatchContext ctx) {
        Object required = c.attr("required_reticle");
        if (required == null) {
            return 0.0;
        }
        Map<String, Object> eq = ctx.state().equipment(ctx.equipmentId());
        Object mounted = eq == null ? null : eq.get("mounted_reticles");
        boolean matched = mounted instanceof Collection<?> col && col.contains(required);
        return matched ? 0.0 : changeCost;
    }

    @Override
    public String explain(Candidate c, DispatchContext ctx) {
        double cost = ((Number) compute(c, ctx)).doubleValue();
        return String.format("setup_cost=%.0f (%s)", cost, cost == 0 ? "无需换罩" : "需换罩");
    }
}
