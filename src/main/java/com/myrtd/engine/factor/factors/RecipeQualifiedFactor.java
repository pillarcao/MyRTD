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
 * recipe 资格因子（对应 WaferView：sublot 的 recipe 须在设备 qual_recipes 内）。
 * 候选 recipe 在设备认证 recipe 列表中=1（可跑），否则=0（机台做不了，应硬过滤剔除）。
 * 作硬 Filter：{@code recipe_qualified == true}。
 */
public class RecipeQualifiedFactor implements Factor {

    @Override
    public String key() {
        return "recipe_qualified";
    }

    @Override
    public Object compute(Candidate c, DispatchContext ctx) {
        Object recipe = c.attr("recipe");
        if (recipe == null) return 1;                       // 无 recipe 要求视为合格
        Map<String, Object> eq = ctx.state().equipment(ctx.equipmentId());
        Object qual = eq == null ? null : eq.get("qual_recipes");
        boolean ok = qual instanceof Collection<?> col && col.contains(recipe);
        return ok ? 1 : 0;
    }

    @Override
    public String explain(Candidate c, DispatchContext ctx) {
        boolean ok = ((Number) compute(c, ctx)).intValue() == 1;
        return "recipe_qualified=" + (ok ? "合格" : "不合格(机台未认证此recipe)") + " recipe=" + c.attr("recipe");
    }

    @Override
    public FactorMeta describe() {
        return FactorMeta.of("recipe_qualified", "recipe资格",
                "候选 recipe 是否在设备认证 recipe(qual_recipes)内（WaferView 资格校验）；硬过滤 == true",
                FactorCategory.能力, ValueType.BOOLEAN, true, "FILTER", "SORT");
    }
}
