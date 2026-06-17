package com.myrtd.engine.factor.factors;

import com.myrtd.engine.Candidate;
import com.myrtd.engine.DispatchContext;
import com.myrtd.engine.factor.Factor;
import com.myrtd.engine.factor.FactorCategory;
import com.myrtd.engine.factor.FactorMeta;
import com.myrtd.engine.factor.ValueType;

/**
 * FIFO 等待时长因子（rule-model.md §2，公平性兜底键）。
 * 读 lot 进站时间（epoch millis），返回等待分钟数；越久越优先（同分时打破僵局）。
 */
public class FifoTimeFactor implements Factor {

    @Override
    public String key() {
        return "fifo_time";
    }

    @Override
    public FactorMeta describe() {
        return FactorMeta.of("fifo_time", "FIFO等待",
                "lot 进站后的等待时长（分钟）；越久越优先，常作排序兜底键打破僵局",
                FactorCategory.公平, ValueType.NUMBER, true, "SORT");
    }

    @Override
    public Object compute(Candidate c, DispatchContext ctx) {
        Object arrived = c.attr("fifo_time");
        if (!(arrived instanceof Number n)) {
            return 0.0;
        }
        double minutes = (ctx.now() - n.longValue()) / 60000.0;
        return Math.max(0.0, minutes);
    }

    @Override
    public String explain(Candidate c, DispatchContext ctx) {
        return String.format("fifo_wait=%.0fmin", ((Number) compute(c, ctx)).doubleValue());
    }
}
