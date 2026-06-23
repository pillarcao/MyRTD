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

        // 模式一：多键排序（mask_match 优先 → 严格按组, 避免换罩）
        runRule(interpreter, ctx, buildLithoKeysRule(), "litho-keys (多键排序)");

        // 模式二：加权打分（紧急度/急单 可在权衡中反超换罩成本）
        runRule(interpreter, ctx, buildLithoWeightedRule(), "litho-weighted (加权打分)");
    }

    private static void runRule(RuleInterpreter interpreter, DispatchContext ctx, RtdRule rule, String title) {
        Decision decision = interpreter.evaluate(rule, ctx, "demo-" + rule.id());

        System.out.println("\n==== 设备 SCANNER-03 派工决策 [" + title + "] ====");
        decision.recommended().ifPresentOrElse(
                c -> System.out.println("推荐派工: " + c.lotId()),
                () -> System.out.println("无可行候选"));

        System.out.println("-- 排序候选 --");
        System.out.printf("%-4s %-9s %-8s %s%n", "#", "Lot", "标签", "因子");
        DecisionTrace t = decision.trace();
        for (DecisionTrace.CandidateTrace c : t.candidates()) {
            System.out.printf("%-4d %-9s %-8s %s%n",
                    c.rank(), c.lotId(),
                    c.tags().isEmpty() ? "-" : String.join(",", c.tags()),
                    c.factorExplains());
        }

        System.out.print("-- 管道轨迹: ");
        for (DecisionTrace.StepTrace s : t.steps()) {
            System.out.printf("%s(%d→%d) ", s.op(), s.inputCount(), s.outputCount());
        }
        System.out.println();
    }

    /** 多键排序规则（与 data.sql 的 litho-default pipeline_json 等价）。 */
    private static RtdRule buildLithoKeysRule() {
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

        return new RtdRule("litho-keys",
                new RtdRule.Envelope("EQUIPMENT_IDLE", new RtdRule.Scope("area", "PHOTO")),
                pipeline);
    }

    /** 加权打分规则：紧急度/急单 与 换罩成本/交期 在同一综合分里权衡。 */
    private static RtdRule buildLithoWeightedRule() {
        List<RtdRule.PipelineStep> pipeline = List.of(
                new RtdRule.PipelineStep("LIST", Map.of(
                        "wipStates", List.of("WAITING", "RUNNABLE"))),
                new RtdRule.PipelineStep("DERIVE", Map.of(
                        "factors", List.of("q_time_urgency", "mask_match", "cr", "setup_cost", "hot_lot"))),
                new RtdRule.PipelineStep("FILTER", Map.of(
                        "rules", List.of(
                                Map.of("factor", "mask_match", "mode", "soft", "tag", "UNMATCHED")))),
                new RtdRule.PipelineStep("GROUP", Map.of("by", "none")),
                new RtdRule.PipelineStep("SORT", Map.of(
                        "mode", "weighted",
                        "score", List.of(
                                Map.of("factor", "q_time_urgency", "weight", 40),
                                Map.of("factor", "hot_lot", "weight", 30),
                                Map.of("factor", "setup_cost", "weight", 15, "invert", true),
                                Map.of("factor", "cr", "weight", 15, "invert", true)))),
                new RtdRule.PipelineStep("SELECT", Map.of("mode", "TOP_N", "n", 5)),
                new RtdRule.PipelineStep("ACTION", Map.of("type", "RECOMMEND")));

        return new RtdRule("litho-weighted",
                new RtdRule.Envelope("EQUIPMENT_IDLE", new RtdRule.Scope("area", "PHOTO")),
                pipeline);
    }
}
