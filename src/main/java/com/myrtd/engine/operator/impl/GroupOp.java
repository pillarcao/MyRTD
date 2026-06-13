package com.myrtd.engine.operator.impl;

import com.myrtd.engine.Candidate;
import com.myrtd.engine.DispatchContext;
import com.myrtd.engine.operator.Operator;

import java.util.List;
import java.util.Map;

/**
 * GROUP/BATCH 算子（rule-model.md §6.2）。批处理设备（炉管/扩散）凑批用。
 * config:
 * <pre>
 * { "by": "none" }                         // 非批处理: 透传
 * { "batchBy": "recipe", "minBatch": 4, "maxBatch": 6,
 *   "lookahead": { "enabled": true, "horizonMin": 30, "waitIfBelowMin": true, "qtimeGuard": true } }
 * </pre>
 *
 * <p>基础实现：按 batchBy 属性给候选打 {@code batch:<key>} 标签分组。
 * look-ahead 凑批（"现在开 vs 再等"）的权衡逻辑为 TODO，需接入到料预测 + Q-time 死线守护。
 */
public class GroupOp implements Operator {

    @Override
    public String op() {
        return "GROUP";
    }

    @Override
    public List<Candidate> apply(List<Candidate> in, Map<String, Object> config, DispatchContext ctx) {
        Object batchBy = config.get("batchBy");
        if (batchBy == null || "none".equals(config.get("by"))) {
            return in; // 非批处理设备，透传
        }
        // 基础分组：按 batchBy 属性打标签
        for (Candidate c : in) {
            Object key = c.attr(String.valueOf(batchBy));
            c.tag("batch:" + key);
        }
        // TODO look-ahead 凑批：
        //  1. 候选不足 minBatch 时，查 horizonMin 内将到达的同类 lot；
        //  2. 若等待不触发任何已在批 lot 的 Q-time 死线(qtimeGuard) → 标记 WAIT_FOR_BATCH；
        //  3. 否则即时开批(greedy 兜底)。
        return in;
    }
}
