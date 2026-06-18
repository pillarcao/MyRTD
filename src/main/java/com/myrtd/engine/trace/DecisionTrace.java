package com.myrtd.engine.trace;

import java.util.List;

/**
 * 决策追溯（可拔查的底座，architecture.md §5 / rule-model.md §5）。
 * 记录管道每级算子的输入/输出，以及最终候选的因子取值与名次。
 *
 * @param decisionId 决策唯一 ID
 * @param equipmentId 设备
 * @param ruleId     生效规则
 * @param ts         决策时刻（epoch millis）
 * @param steps      各算子执行轨迹
 * @param candidates 最终候选（含因子值/名次/标签/解释）
 * @param filtered   被硬过滤剔除的候选（含剔除原因标签），让"过滤"也可拔查
 */
public record DecisionTrace(
        String decisionId,
        String equipmentId,
        String ruleId,
        long ts,
        List<StepTrace> steps,
        List<CandidateTrace> candidates,
        List<CandidateTrace> filtered
) {

    /** 单个算子的执行轨迹。 */
    public record StepTrace(
            String op,
            int inputCount,
            int outputCount,
            String notes
    ) {}

    /** 单个候选的追溯明细。 */
    public record CandidateTrace(
            String lotId,
            int rank,
            List<String> tags,
            List<String> factorExplains
    ) {}
}
