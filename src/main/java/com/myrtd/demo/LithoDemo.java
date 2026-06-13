package com.myrtd.demo;

import com.myrtd.engine.DispatchContext;
import com.myrtd.engine.EngineBootstrap;
import com.myrtd.engine.factor.FactorRegistry;
import com.myrtd.engine.rule.Decision;
import com.myrtd.engine.rule.RtdRule;
import com.myrtd.engine.rule.RuleInterpreter;
import com.myrtd.engine.trace.DecisionTrace;

import java.util.List;
import java.util.Map;

/**
 * 端到端 Demo：在光刻场景跑通 LIST→DERIVE→FILTER→GROUP→SORT→SELECT→ACTION，打印决策与追溯。
 * 纯 Java、无框架，可直接 main 运行验证引擎抽象。
 *
 * <p>规则等价于 resources/data.sql 的 litho-default（此处用程序化构造，避免 POC 阶段引入 JSON 解析）。
 */
public class LithoDemo {

    public static void main(String[] args) {
        FactorRegistry factors = EngineBootstrap.defaultFactors();
        RuleInterpreter interpreter = EngineBootstrap.newInterpreter();

        DispatchContext ctx = new DispatchContext(
                "SCANNER-03", "PHOTO",
                System.currentTimeMillis(),
                factors,
                new InMemoryStateView());

        Decision decision = interpreter.evaluate(buildLithoRule(), ctx, "demo-001");

        System.out.println("==== 设备 SCANNER-03 派工决策 (rule=litho-default) ====");
        decision.recommended().ifPresentOrElse(
                c -> System.out.println("推荐派工: " + c.lotId()),
                () -> System.out.println("无可行候选"));

        System.out.println("\n-- 排序候选 --");
        System.out.printf("%-4s %-9s %-8s %s%n", "#", "Lot", "标签", "因子");
        DecisionTrace t = decision.trace();
        for (DecisionTrace.CandidateTrace c : t.candidates()) {
            System.out.printf("%-4d %-9s %-8s %s%n",
                    c.rank(), c.lotId(),
                    c.tags().isEmpty() ? "-" : String.join(",", c.tags()),
                    c.factorExplains());
        }

        System.out.println("\n-- 管道执行轨迹 (可拔查) --");
        for (DecisionTrace.StepTrace s : t.steps()) {
            System.out.printf("  %-8s  in=%-3d out=%-3d%n", s.op(), s.inputCount(), s.outputCount());
        }
    }

    /** 程序化构造 litho-default 规则（与 data.sql 的 pipeline_json 等价）。 */
    private static RtdRule buildLithoRule() {
        List<RtdRule.PipelineStep> pipeline = List.of(
                new RtdRule.PipelineStep("LIST", Map.of(
                        "wipStates", List.of("WAITING", "RUNNABLE"))),
                new RtdRule.PipelineStep("DERIVE", Map.of(
                        "factors", List.of("q_time_urgency", "mask_match"))),
                new RtdRule.PipelineStep("FILTER", Map.of(
                        "rules", List.of(
                                Map.of("factor", "mask_match", "mode", "soft", "tag", "UNMATCHED")))),
                new RtdRule.PipelineStep("GROUP", Map.of("by", "none")),
                new RtdRule.PipelineStep("SORT", Map.of(
                        "mode", "keys",
                        "keys", List.of(
                                Map.of("factor", "mask_match", "dir", "desc", "order", 1),
                                Map.of("factor", "q_time_urgency", "dir", "desc", "order", 2)))),
                new RtdRule.PipelineStep("SELECT", Map.of("mode", "TOP_N", "n", 5)),
                new RtdRule.PipelineStep("ACTION", Map.of("type", "RECOMMEND")));

        return new RtdRule(
                "litho-default",
                new RtdRule.Envelope("EQUIPMENT_IDLE", new RtdRule.Scope("area", "PHOTO")),
                pipeline);
    }
}
