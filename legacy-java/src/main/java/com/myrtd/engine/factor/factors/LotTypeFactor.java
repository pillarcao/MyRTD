package com.myrtd.engine.factor.factors;

import com.myrtd.engine.Candidate;
import com.myrtd.engine.DispatchContext;
import com.myrtd.engine.factor.Factor;
import com.myrtd.engine.factor.FactorCategory;
import com.myrtd.engine.factor.FactorMeta;
import com.myrtd.engine.factor.ValueType;

/**
 * 批次用途类型因子。读 lot 的 {@code lot_type}（PRODUCTION/ENGINEERING/QUAL/MONITOR）。
 * 典型用法：Filter 排除工程/监控片，或仅派量产片（lot_type == "PRODUCTION"）。
 */
public class LotTypeFactor implements Factor {

    @Override
    public String key() {
        return "lot_type";
    }

    @Override
    public Object compute(Candidate c, DispatchContext ctx) {
        Object t = c.attr("lot_type");
        return t == null ? "" : String.valueOf(t);
    }

    @Override
    public FactorMeta describe() {
        return FactorMeta.of("lot_type", "批次用途",
                "批次用途类型 PRODUCTION/ENGINEERING/QUAL/MONITOR；常用于 Filter 排除工程/监控片或仅派量产",
                FactorCategory.优先级, ValueType.STRING, null, "FILTER", "DERIVE", "GROUP");
    }
}
