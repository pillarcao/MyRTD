package com.myrtd.demo;

import com.myrtd.engine.DispatchContext;
import com.myrtd.engine.EngineBootstrap;
import com.myrtd.engine.factor.FactorRegistry;
import com.myrtd.engine.rule.Decision;
import com.myrtd.engine.rule.RtdRule;
import com.myrtd.engine.rule.RuleParser;
import com.myrtd.engine.rule.RuleInterpreter;
import com.myrtd.engine.trace.DecisionTrace;

/**
 * 验证"配置中心 → 引擎"：用 {@link RuleParser} 解析与 data.sql 完全一致的 pipeline_json，
 * 反序列化成 RtdRule 后直接运行。证明改 JSON 规则即生效，无需改代码。
 */
public class JsonRuleDemo {

    // 与 resources/data.sql 的 litho-default.pipeline_json 一字不差
    private static final String PIPELINE_JSON = """
            [
              {"op":"LIST","source":"area_wip","wipStates":["WAITING","RUNNABLE"]},
              {"op":"DERIVE","factors":["q_time_urgency","mask_match"]},
              {"op":"FILTER","rules":[
                 {"factor":"mask_match","mode":"soft","tag":"UNMATCHED"}
              ]},
              {"op":"GROUP","by":"none"},
              {"op":"SORT","mode":"keys","keys":[
                 {"factor":"mask_match","dir":"desc","order":1},
                 {"factor":"q_time_urgency","dir":"desc","order":2}
              ]},
              {"op":"SELECT","mode":"TOP_N","n":5},
              {"op":"ACTION","type":"RECOMMEND"}
            ]
            """;

    public static void main(String[] args) {
        RuleParser parser = new RuleParser();
        RtdRule rule = parser.parseRule(
                "litho-default", "area", "PHOTO", "EQUIPMENT_IDLE", PIPELINE_JSON);

        System.out.println("已从 JSON 解析规则: " + rule.id()
                + " (算子数=" + rule.pipeline().size() + ", scope=" + rule.envelope().scope().target() + ")");

        FactorRegistry factors = EngineBootstrap.defaultFactors();
        RuleInterpreter interpreter = EngineBootstrap.newInterpreter();
        DispatchContext ctx = new DispatchContext(
                "SCANNER-03", "PHOTO", System.currentTimeMillis(), factors, new InMemoryStateView());

        Decision d = interpreter.evaluate(rule, ctx, "json-demo-001");
        System.out.println("推荐派工: " + d.recommended().map(c -> c.lotId()).orElse("无"));
        System.out.println("-- 排序 --");
        for (DecisionTrace.CandidateTrace c : d.trace().candidates()) {
            System.out.printf("  #%d %s %s%n", c.rank(), c.lotId(),
                    c.tags().isEmpty() ? "" : c.tags());
        }
    }
}
