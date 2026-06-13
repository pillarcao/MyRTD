package com.myrtd.engine;

import com.myrtd.engine.factor.FactorRegistry;
import com.myrtd.engine.factor.factors.MaskMatchFactor;
import com.myrtd.engine.factor.factors.QTimeUrgencyFactor;
import com.myrtd.engine.operator.OperatorRegistry;
import com.myrtd.engine.operator.impl.ActionOp;
import com.myrtd.engine.operator.impl.DeriveOp;
import com.myrtd.engine.operator.impl.FilterOp;
import com.myrtd.engine.operator.impl.GroupOp;
import com.myrtd.engine.operator.impl.ListOp;
import com.myrtd.engine.operator.impl.SelectOp;
import com.myrtd.engine.operator.impl.SortOp;
import com.myrtd.engine.rule.RuleInterpreter;

/**
 * 引擎装配：注册内置 7 个算子与示例因子，产出可用的 {@link RuleInterpreter}。
 * 接入 Spring 时改为 @Configuration / @Bean；此处提供无框架的纯 Java 装配，便于单测与演示。
 */
public final class EngineBootstrap {

    private EngineBootstrap() {}

    /** 注册内置算子（稳定内核）。 */
    public static OperatorRegistry defaultOperators() {
        OperatorRegistry reg = new OperatorRegistry();
        reg.register(new ListOp());
        reg.register(new DeriveOp());
        reg.register(new FilterOp());
        reg.register(new GroupOp());
        reg.register(new SortOp());
        reg.register(new SelectOp());
        reg.register(new ActionOp());
        return reg;
    }

    /** 注册示例因子。实际项目按工序区扩充（加因子 = 引擎零改动）。 */
    public static FactorRegistry defaultFactors() {
        FactorRegistry reg = new FactorRegistry();
        reg.register(new QTimeUrgencyFactor());
        reg.register(new MaskMatchFactor());
        // TODO: CriticalRatioFactor / SetupCostFactor / HotLotFactor /
        //       BottleneckStarvingFactor / WipCapPressureFactor / FifoTimeFactor / ...
        return reg;
    }

    public static RuleInterpreter newInterpreter() {
        return new RuleInterpreter(defaultOperators());
    }
}
