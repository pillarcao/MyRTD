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
 * 光罩匹配因子。需求光罩是否已装载于当前设备：
 * 匹配=1（无需换罩，优先），不匹配=0（需换罩，setup 代价）。
 * 既可作 Sort 键（避免换罩），也可作软 Filter 打 UNMATCHED 标签。
 */
public class MaskMatchFactor implements Factor {

    @Override
    public String key() {
        return "mask_match";
    }

    @Override
    public FactorMeta describe() {
        return FactorMeta.of("mask_match", "光罩匹配",
                "所需光罩是否已装载于当前设备（匹配=1，需换罩=0）；可作软 Filter 打标或 Sort 键避免换罩",
                FactorCategory.资源, ValueType.BOOLEAN, true, "FILTER", "SORT", "GROUP");
    }

    @Override
    public Object compute(Candidate c, DispatchContext ctx) {
        Object required = c.attr("required_reticle");
        if (required == null) {
            return 1; // 无光罩需求视为匹配
        }
        Map<String, Object> eq = ctx.state().equipment(ctx.equipmentId());
        Object mounted = eq == null ? null : eq.get("mounted_reticles");
        boolean matched = mounted instanceof Collection<?> col && col.contains(required);
        return matched ? 1 : 0;
    }

    @Override
    public String explain(Candidate c, DispatchContext ctx) {
        boolean matched = ((Number) compute(c, ctx)).intValue() == 1;
        return "mask_match=" + (matched ? "匹配" : "需换罩(unmatched)")
                + " required=" + c.attr("required_reticle");
    }
}
