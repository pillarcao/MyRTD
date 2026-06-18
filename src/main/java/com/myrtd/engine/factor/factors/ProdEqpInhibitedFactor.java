package com.myrtd.engine.factor.factors;

import com.myrtd.engine.Candidate;
import com.myrtd.engine.DispatchContext;
import com.myrtd.engine.factor.Factor;
import com.myrtd.engine.factor.FactorCategory;
import com.myrtd.engine.factor.FactorMeta;
import com.myrtd.engine.factor.ValueType;

/**
 * 产品×设备禁投因子（对应 WaferView DPROD_EQP_NG：某产品禁止在某设备上跑）。
 * 读候选属性 {@code prod_eqp_inhibited}（由适配器据禁投表预判，1/true=禁投）。
 * 作硬 Filter：{@code prod_eqp_inhibited == false}。
 */
public class ProdEqpInhibitedFactor implements Factor {

    @Override
    public String key() {
        return "prod_eqp_inhibited";
    }

    @Override
    public Object compute(Candidate c, DispatchContext ctx) {
        Object v = c.attr("prod_eqp_inhibited");
        boolean inhibited = Boolean.TRUE.equals(v)
                || (v instanceof Number n && n.doubleValue() != 0)
                || "true".equalsIgnoreCase(String.valueOf(v)) || "Y".equalsIgnoreCase(String.valueOf(v));
        return inhibited ? 1 : 0;
    }

    @Override
    public String explain(Candidate c, DispatchContext ctx) {
        return "prod_eqp_inhibited=" + (((Number) compute(c, ctx)).intValue() == 1 ? "禁投(产品×设备)" : "可投")
                + " prod=" + c.attr("prod_id");
    }

    @Override
    public FactorMeta describe() {
        return FactorMeta.of("prod_eqp_inhibited", "禁投(产品×设备)",
                "该产品是否禁止在本设备上跑（WaferView DPROD_EQP_NG）；硬过滤 == false",
                FactorCategory.能力, ValueType.BOOLEAN, false, "FILTER", "SORT");
    }
}
