package com.myrtd.engine.factor.factors;

import com.myrtd.engine.Candidate;
import com.myrtd.engine.DispatchContext;
import com.myrtd.engine.factor.Factor;
import com.myrtd.engine.factor.FactorCategory;
import com.myrtd.engine.factor.FactorMeta;
import com.myrtd.engine.factor.ValueType;

/**
 * 批次类别（产品族）因子。读 lot 的 {@code lot_cat}（LOGIC/MEMORY/ANALOG/RF）。
 * 典型用法：Filter 按产品族限定，或 Group 按产品族分批。
 */
public class LotCatFactor implements Factor {

    @Override
    public String key() {
        return "lot_cat";
    }

    @Override
    public Object compute(Candidate c, DispatchContext ctx) {
        Object cat = c.attr("lot_cat");
        return cat == null ? "" : String.valueOf(cat);
    }

    @Override
    public FactorMeta describe() {
        return FactorMeta.of("lot_cat", "批次类别",
                "批次类别/产品族 LOGIC/MEMORY/ANALOG/RF；常用于 Filter 按产品族限定或 Group 分批",
                FactorCategory.资源, ValueType.STRING, null, "FILTER", "DERIVE", "GROUP");
    }
}
