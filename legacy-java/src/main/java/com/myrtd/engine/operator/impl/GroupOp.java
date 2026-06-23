package com.myrtd.engine.operator.impl;

import com.myrtd.engine.Candidate;
import com.myrtd.engine.DispatchContext;
import com.myrtd.engine.operator.Operator;
import com.myrtd.engine.operator.OperatorMeta;
import com.myrtd.engine.operator.ParamSpec;
import com.myrtd.engine.operator.ParamType;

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
    public OperatorMeta describe() {
        ParamSpec lookahead = ParamSpec.object("lookahead", "look-ahead 凑批", false, List.of(
                ParamSpec.scalar("enabled", "启用", ParamType.BOOLEAN, false, false, "是否启用前瞻等待"),
                ParamSpec.scalar("horizonMin", "前瞻窗口(min)", ParamType.NUMBER, false, 30, "预看未来多少分钟内将到达的同类 lot"),
                ParamSpec.scalar("waitIfBelowMin", "不足则等待", ParamType.BOOLEAN, false, true, "不足 minBatch 时是否等待"),
                ParamSpec.scalar("qtimeGuard", "Q-time 守护", ParamType.BOOLEAN, false, true, "等待不得使任何已在批 lot 超 Q-time 死线")
        ), "现在开 vs 再等的权衡（Q-time 为硬上界）");
        return new OperatorMeta("GROUP", "分组/凑批", "批处理设备（炉管/扩散）按属性分组凑批；非批处理透传", List.of(
                ParamSpec.scalar("by", "分组方式", ParamType.STRING, false, "none", "none=非批处理透传"),
                ParamSpec.scalar("batchBy", "凑批属性", ParamType.STRING, false, null, "按哪个候选属性分批，如 recipe"),
                ParamSpec.scalar("minBatch", "最小批量", ParamType.NUMBER, false, null, "凑满下限"),
                ParamSpec.scalar("maxBatch", "最大批量", ParamType.NUMBER, false, null, "批容量上限"),
                lookahead
        ));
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
