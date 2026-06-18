package com.myrtd.engine.trace;

import java.util.ArrayList;
import java.util.List;

/** 管道执行过程中累积 trace，最终构建 {@link DecisionTrace}。 */
public class TraceCollector {

    private final String decisionId;
    private final String equipmentId;
    private final String ruleId;
    private final long ts;
    private final List<DecisionTrace.StepTrace> steps = new ArrayList<>();

    public TraceCollector(String decisionId, String equipmentId, String ruleId, long ts) {
        this.decisionId = decisionId;
        this.equipmentId = equipmentId;
        this.ruleId = ruleId;
        this.ts = ts;
    }

    public void recordStep(String op, int inputCount, int outputCount, String notes) {
        steps.add(new DecisionTrace.StepTrace(op, inputCount, outputCount, notes));
    }

    public DecisionTrace build(List<DecisionTrace.CandidateTrace> candidates,
                               List<DecisionTrace.CandidateTrace> filtered) {
        return new DecisionTrace(decisionId, equipmentId, ruleId, ts,
                List.copyOf(steps), candidates, List.copyOf(filtered));
    }
}
