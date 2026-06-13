package com.myrtd.engine.rule;

import com.myrtd.engine.Candidate;
import com.myrtd.engine.trace.DecisionTrace;

import java.util.List;
import java.util.Optional;

/**
 * 一次派工决策的结果。
 *
 * @param ruleId     生效规则
 * @param equipmentId 设备
 * @param candidates 排序后的候选（Top-N），首位为推荐
 * @param trace      完整决策追溯（可拔查）
 */
public record Decision(
        String ruleId,
        String equipmentId,
        List<Candidate> candidates,
        DecisionTrace trace
) {

    /** 推荐的首选候选（可能为空：无可行候选）。 */
    public Optional<Candidate> recommended() {
        return candidates.isEmpty() ? Optional.empty() : Optional.of(candidates.get(0));
    }
}
