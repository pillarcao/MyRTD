package com.myrtd.engine.factor;

import com.myrtd.engine.Candidate;
import com.myrtd.engine.DispatchContext;

/**
 * 因子：候选的一个可计算属性（rule-model.md §2）。
 * 同一因子可被多个算子复用——这是"算子×因子"抽象的核心。
 *
 * <p>每个因子暴露四种能力：
 * <ul>
 *   <li>{@link #compute} —— 计算值，供 Derive / Sort / 打分。</li>
 *   <li>{@link #asPredicate} —— 谓词判断，供 Filter。</li>
 *   <li>{@link #asGroupKey} —— 分组键，供 Group（可选）。</li>
 *   <li>{@link #explain} —— 人类可读解释，供决策追溯（可拔查）。</li>
 * </ul>
 */
public interface Factor {

    /** 因子唯一 key，如 "q_time_urgency"。 */
    String key();

    /** 计算因子值。 */
    Object compute(Candidate c, DispatchContext ctx);

    /** 谓词形式：默认用通用比较器比较 {@link #compute} 结果。 */
    default boolean asPredicate(Candidate c, DispatchContext ctx, String op, Object value) {
        return Comparisons.compare(compute(c, ctx), op, value);
    }

    /** 分组键：默认即因子值。 */
    default Object asGroupKey(Candidate c, DispatchContext ctx) {
        return compute(c, ctx);
    }

    /** 解释：默认 "key=value"，复杂因子可覆盖给出口径说明。 */
    default String explain(Candidate c, DispatchContext ctx) {
        return key() + "=" + compute(c, ctx);
    }

    /**
     * 自描述元数据，供配置中心目录与校验器使用。默认以 {@link #key()} 兜底，
     * 各因子覆盖给出中文名、分类、值类型与可消费它的算子（rule-model.md §2）。
     */
    default FactorMeta describe() {
        return FactorMeta.of(key(), key(), key(), FactorCategory.能力,
                ValueType.NUMBER, null, "DERIVE", "FILTER", "SORT");
    }
}
