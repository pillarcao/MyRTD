package com.myrtd.engine.rule;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 规则解析：把配置中心 rtd_rule 表的 pipeline_json 反序列化为 {@link RtdRule}。
 * 打通"配置中心 → 引擎"——产线改 JSON 规则即生效，无需改代码。
 *
 * <p>每个 pipeline 元素是一个对象：{@code op} 字段为算子类型，其余字段原样进 config map。
 * Jackson 将 JSON 对象→Map、数组→List、数字→Integer/Double，正是各算子期望的类型。
 */
public class RuleParser {

    private final ObjectMapper mapper = new ObjectMapper();

    /** 解析 pipeline JSON 数组为算子步骤列表。 */
    public List<RtdRule.PipelineStep> parsePipeline(String pipelineJson) {
        try {
            List<Map<String, Object>> raw =
                    mapper.readValue(pipelineJson, new TypeReference<List<Map<String, Object>>>() {});
            List<RtdRule.PipelineStep> steps = new ArrayList<>(raw.size());
            for (Map<String, Object> node : raw) {
                Object op = node.get("op");
                if (op == null) {
                    throw new IllegalArgumentException("pipeline 步骤缺少 op 字段: " + node);
                }
                Map<String, Object> config = new LinkedHashMap<>(node);
                config.remove("op");
                steps.add(new RtdRule.PipelineStep(String.valueOf(op), config));
            }
            return steps;
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalArgumentException("pipeline_json 解析失败: " + e.getOriginalMessage(), e);
        }
    }

    /** 由 rtd_rule 表的字段 + pipeline_json 构建完整规则。 */
    public RtdRule parseRule(String id, String scopeLevel, String scopeTarget,
                             String trigger, String pipelineJson) {
        return new RtdRule(
                id,
                new RtdRule.Envelope(trigger, new RtdRule.Scope(scopeLevel, scopeTarget)),
                parsePipeline(pipelineJson));
    }
}
