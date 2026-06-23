package com.myrtd.engine.rule;

import java.util.List;
import java.util.Map;

/**
 * 一条 RTD 规则 = 信封(Envelope) + 管道(Pipeline)（rule-model.md §1 / §3）。
 * 通常由配置中心以 JSON 反序列化得到，版本化存储，按 scope 就近覆盖。
 */
public record RtdRule(
        String id,
        Envelope envelope,
        List<PipelineStep> pipeline
) {

    /** 规则信封：何时触发、作用于何范围。 */
    public record Envelope(
            String trigger,   // EQUIPMENT_IDLE / LOT_ARRIVAL / TIMER / MANUAL
            Scope scope
    ) {}

    /** 作用范围，支持 global→area→eq_group→eq 就近覆盖。 */
    public record Scope(
            String level,     // global | area | eq_group | eq
            String target
    ) {}

    /**
     * 管道中的一个算子步骤。
     *
     * @param op     算子类型（LIST/DERIVE/FILTER/GROUP/SORT/SELECT/ACTION）
     * @param config 该算子的配置（其余 JSON 字段原样进此 map）
     */
    public record PipelineStep(
            String op,
            Map<String, Object> config
    ) {}
}
