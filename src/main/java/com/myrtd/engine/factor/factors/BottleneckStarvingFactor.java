package com.myrtd.engine.factor.factors;

import com.myrtd.engine.Candidate;
import com.myrtd.engine.DispatchContext;
import com.myrtd.engine.factor.Factor;
import com.myrtd.engine.factor.FactorCategory;
import com.myrtd.engine.factor.FactorMeta;
import com.myrtd.engine.factor.ValueType;

/**
 * 瓶颈喂料因子（rule-model.md §6.1，TOC "别让瓶颈饿着"）。
 * 当下游瓶颈站 WIP 低于缓冲下限时返回正的"饥饿度"，喂料瓶颈的 lot 因此加分。
 *
 * <p>POC 简化：按工序区 WIP 计算饥饿度，未区分 lot 是否真正流向该瓶颈。
 * 生产应结合工艺路线判断 lot 下一瓶颈站，并按真实缓冲水位计算。
 */
public class BottleneckStarvingFactor implements Factor {

    private final String bottleneckArea;
    private final int lowWatermark;

    public BottleneckStarvingFactor(String bottleneckArea, int lowWatermark) {
        this.bottleneckArea = bottleneckArea;
        this.lowWatermark = Math.max(0, lowWatermark);
    }

    @Override
    public String key() {
        return "bottleneck_starving";
    }

    @Override
    public FactorMeta describe() {
        return FactorMeta.of("bottleneck_starving", "瓶颈喂料",
                "下游瓶颈站 WIP 低于缓冲下限时的饥饿度（TOC '别让瓶颈饿着'）；值越大越应喂料、越优先",
                FactorCategory.产能, ValueType.NUMBER, true, "SORT");
    }

    @Override
    public Object compute(Candidate c, DispatchContext ctx) {
        int wip = ctx.state().wipCount(bottleneckArea);
        return (double) Math.max(0, lowWatermark - wip);
    }

    @Override
    public String explain(Candidate c, DispatchContext ctx) {
        double starving = ((Number) compute(c, ctx)).doubleValue();
        return String.format("bottleneck_starving=%.0f (瓶颈区%s, 下限%d)", starving, bottleneckArea, lowWatermark);
    }
}
