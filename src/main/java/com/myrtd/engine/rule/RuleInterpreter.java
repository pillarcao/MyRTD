package com.myrtd.engine.rule;

import com.myrtd.engine.Candidate;
import com.myrtd.engine.DispatchContext;
import com.myrtd.engine.factor.Factor;
import com.myrtd.engine.operator.Operator;
import com.myrtd.engine.operator.OperatorRegistry;
import com.myrtd.engine.trace.DecisionTrace;
import com.myrtd.engine.trace.TraceCollector;

import java.util.ArrayList;
import java.util.List;

/**
 * 规则解释器：把 RtdRule 的 pipeline 翻译为算子链顺序执行（rule-model.md §5）。
 * 候选集在算子间流动，每级记录输入/输出数到 trace，最终产出可拔查的 {@link Decision}。
 *
 * <p>引擎内核——稳定、与具体业务规则无关。新增派工逻辑靠加因子/调配置，不改本类。
 */
public class RuleInterpreter {

    private final OperatorRegistry operators;

    public RuleInterpreter(OperatorRegistry operators) {
        this.operators = operators;
    }

    /**
     * 执行一条规则。
     *
     * @param decisionId 决策 ID（建议由触发事件携带，保证回放可重现）
     */
    public Decision evaluate(RtdRule rule, DispatchContext ctx, String decisionId) {
        TraceCollector trace = new TraceCollector(decisionId, ctx.equipmentId(), rule.id(), ctx.now());

        List<Candidate> set = new ArrayList<>();
        for (RtdRule.PipelineStep step : rule.pipeline()) {
            Operator op = operators.get(step.op());
            int before = set.size();
            set = op.apply(set, step.config() == null ? java.util.Map.of() : step.config(), ctx);
            trace.recordStep(step.op(), before, set.size(), null);
        }

        DecisionTrace built = trace.build(buildCandidateTraces(set, ctx));
        return new Decision(rule.id(), ctx.equipmentId(), List.copyOf(set), built);
    }

    /** 为最终候选构建追溯明细：名次、标签、各因子的人类可读解释。 */
    private List<DecisionTrace.CandidateTrace> buildCandidateTraces(List<Candidate> set, DispatchContext ctx) {
        List<DecisionTrace.CandidateTrace> traces = new ArrayList<>(set.size());
        for (Candidate c : set) {
            List<String> explains = new ArrayList<>();
            for (String factorKey : c.factorValues().keySet()) {
                if (factorKey.startsWith("_")) {
                    explains.add(factorKey + "=" + c.factor(factorKey)); // 内部派生值，如 _score
                    continue;
                }
                if (ctx.factors().has(factorKey)) {
                    Factor f = ctx.factors().get(factorKey);
                    explains.add(f.explain(c, ctx));
                }
            }
            traces.add(new DecisionTrace.CandidateTrace(
                    c.lotId(), c.rank(), List.copyOf(c.tags()), explains));
        }
        return traces;
    }
}
