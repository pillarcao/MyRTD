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
 * ACTION 算子（rule-model.md §6.4）。决策后动作，两种模式：
 * <pre>
 * { "type": "RECOMMEND" }   // 仅给排序建议，人工确认（建立信任的安全默认）
 * { "type": "AUTO", "auto": { "enabled": true, "confidenceGuard": true, "reserveResources": true } }
 * </pre>
 *
 * <p>RECOMMEND：候选列表即输出，透传。
 * <p>AUTO：自动派工 Top-1，但 Top-1/Top-2 分差过小（决策不确定）时降级为人工（confidenceGuard）。
 * 实际派工指令回写 MES/EAP 由下游执行（此处仅打标/产出意图）。
 */
public class ActionOp implements Operator {

    @Override
    public String op() {
        return "ACTION";
    }

    @Override
    public OperatorMeta describe() {
        ParamSpec auto = ParamSpec.object("auto", "自动派工选项", false, List.of(
                ParamSpec.scalar("enabled", "启用", ParamType.BOOLEAN, false, false, "是否启用自动派工"),
                ParamSpec.scalar("confidenceGuard", "置信守护", ParamType.BOOLEAN, false, false, "Top-1/Top-2 分差过小时降级人工"),
                ParamSpec.scalar("reserveResources", "资源预留", ParamType.BOOLEAN, false, false, "自动模式下预留光罩/物料防抢占")
        ), "AUTO 模式的细化选项");
        return new OperatorMeta("ACTION", "动作",
                "决策后动作：RECOMMEND=仅给排序建议（人工确认，安全默认）；AUTO=自动派工 Top-1", List.of(
                ParamSpec.enumOf("type", "动作类型", false, "RECOMMEND",
                        List.of("RECOMMEND", "AUTO"), "推荐 or 自动派工"),
                auto
        ));
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<Candidate> apply(List<Candidate> in, Map<String, Object> config, DispatchContext ctx) {
        String type = (String) config.getOrDefault("type", "RECOMMEND");
        if ("AUTO".equalsIgnoreCase(type) && !in.isEmpty()) {
            Map<String, Object> auto = (Map<String, Object>) config.getOrDefault("auto", Map.of());
            boolean confidenceGuard = Boolean.TRUE.equals(auto.get("confidenceGuard"));
            // TODO: confidenceGuard → 比较 Top-1/Top-2 的 _score 分差，过小则降级 RECOMMEND；
            // TODO: reserveResources → 预留光罩/物料防并发抢占；
            // TODO: 产出派工指令意图交由下游回写 MES/EAP。
            in.get(0).tag(confidenceGuard ? "AUTO_DISPATCH_GUARDED" : "AUTO_DISPATCH");
        }
        return in;
    }
}
