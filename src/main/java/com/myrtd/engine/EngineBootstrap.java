package com.myrtd.engine;

import com.myrtd.engine.factor.FactorRegistry;
import com.myrtd.engine.factor.factors.BottleneckStarvingFactor;
import com.myrtd.engine.factor.factors.CriticalRatioFactor;
import com.myrtd.engine.factor.factors.FifoTimeFactor;
import com.myrtd.engine.factor.factors.HotLotFactor;
import com.myrtd.engine.factor.factors.LotCatFactor;
import com.myrtd.engine.factor.factors.LotTypeFactor;
import com.myrtd.engine.factor.factors.MaskMatchFactor;
import com.myrtd.engine.factor.factors.OnHoldFactor;
import com.myrtd.engine.factor.factors.OpeProgressFactor;
import com.myrtd.engine.factor.factors.PriorityFactor;
import com.myrtd.engine.factor.factors.ProdEqpInhibitedFactor;
import com.myrtd.engine.factor.factors.RecipeQualifiedFactor;
import com.myrtd.engine.factor.factors.QTimeUrgencyFactor;
import com.myrtd.engine.factor.factors.SetupCostFactor;
import com.myrtd.engine.factor.factors.WipCapPressureFactor;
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
        reg.register(new QTimeUrgencyFactor());     // 时效: Q-time 指数紧急度
        reg.register(new MaskMatchFactor());        // 资源: 光罩匹配
        reg.register(new CriticalRatioFactor());    // 交期: 关键比
        reg.register(new SetupCostFactor());        // 换型: 换罩成本
        reg.register(new HotLotFactor());           // 优先级: 急单
        reg.register(new FifoTimeFactor());         // 公平: FIFO 等待
        reg.register(new LotTypeFactor());          // 用途: 量产/工程/质量/监控
        reg.register(new LotCatFactor());           // 类别: 产品族
        reg.register(new PriorityFactor());         // 优先级: 旧 MES 选货码 P (DLOT.PRIORITY)
        reg.register(new OpeProgressFactor());      // 进度: 旧 MES 选货码 S (ope_progress)
        reg.register(new RecipeQualifiedFactor());  // 能力: recipe 资格(WaferView qual)
        reg.register(new OnHoldFactor());           // 能力: HOLD 扣留
        reg.register(new ProdEqpInhibitedFactor()); // 能力: 产品×设备 禁投
        // 瓶颈/WIP 因子需配置目标区与水位，按工序区实例化（此处用光刻示例值）
        reg.register(new BottleneckStarvingFactor("PHOTO", 10));
        reg.register(new WipCapPressureFactor("PHOTO", 50));
        return reg;
    }

    public static RuleInterpreter newInterpreter() {
        return new RuleInterpreter(defaultOperators());
    }
}
