package com.myrtd.engine.rule;

import com.myrtd.engine.factor.Factor;
import com.myrtd.engine.factor.FactorRegistry;
import com.myrtd.engine.operator.Operator;
import com.myrtd.engine.operator.OperatorMeta;
import com.myrtd.engine.operator.OperatorRegistry;
import com.myrtd.engine.operator.ParamSpec;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 规则校验器：把业务配置的规则（pipeline 步骤）对照自描述目录核对，
 * 让"配错的规则配不进去"。这是业务自助配置的安全网（依赖 OperatorMeta/FactorMeta）。
 *
 * <p>校验项：
 * <ul>
 *   <li>管道非空、算子已注册；</li>
 *   <li>各算子的必填参数齐全、枚举取值合法、类型大体匹配；</li>
 *   <li>FACTOR_REF 参数引用的因子已注册（递归进 LIST/OBJECT）；</li>
 *   <li>结构性提示（warning）：首步建议为 LIST、建议以 SELECT/ACTION 收口等。</li>
 * </ul>
 */
public class RuleValidator {

    private final OperatorRegistry operators;
    private final FactorRegistry factors;

    public RuleValidator(OperatorRegistry operators, FactorRegistry factors) {
        this.operators = operators;
        this.factors = factors;
    }

    public RuleValidation validate(List<RtdRule.PipelineStep> pipeline) {
        List<String> errors = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        if (pipeline == null || pipeline.isEmpty()) {
            errors.add("管道为空：至少需要一个算子步骤（建议从 LIST 取候选开始）。");
            return RuleValidation.of(errors, warnings);
        }

        for (int i = 0; i < pipeline.size(); i++) {
            RtdRule.PipelineStep step = pipeline.get(i);
            String where = "第" + (i + 1) + "步";
            String op = step.op();
            if (op == null || op.isBlank()) {
                errors.add(where + "缺少算子类型(op)。");
                continue;
            }
            if (!operators.has(op)) {
                errors.add(where + "算子未注册: " + op + "（可用: " + registeredOps() + "）。");
                continue;
            }
            OperatorMeta meta = operators.get(op).describe();
            Map<String, Object> config = step.config() == null ? Map.of() : step.config();
            for (ParamSpec spec : meta.params()) {
                validateParam(spec, config.containsKey(spec.name()) ? config.get(spec.name()) : MISSING,
                        where + " " + op + "." + spec.name(), errors);
            }
        }

        // 结构性提示（不阻断）
        if (!"LIST".equals(pipeline.get(0).op())) {
            warnings.add("管道首步通常应为 LIST（取候选）。当前首步为 " + pipeline.get(0).op() + "。");
        }
        String last = pipeline.get(pipeline.size() - 1).op();
        if (!"ACTION".equals(last) && !"SELECT".equals(last)) {
            warnings.add("管道通常以 SELECT/ACTION 收口。当前末步为 " + last + "。");
        }

        return RuleValidation.of(errors, warnings);
    }

    private static final Object MISSING = new Object();

    /** 按 ParamSpec 递归校验一个配置值。 */
    private void validateParam(ParamSpec spec, Object value, String path, List<String> errors) {
        boolean present = value != MISSING && value != null;
        if (!present) {
            if (spec.required()) errors.add(path + " 为必填项，缺失。");
            return;
        }
        switch (spec.type()) {
            case ENUM -> {
                if (!spec.enumValues().contains(String.valueOf(value))) {
                    errors.add(path + " 取值非法: " + value + "（合法: " + spec.enumValues() + "）。");
                }
            }
            case FACTOR_REF -> {
                if (!factors.has(String.valueOf(value))) {
                    errors.add(path + " 引用了未注册的因子: " + value + "（可用见 /api/catalog）。");
                }
            }
            case NUMBER -> {
                if (!(value instanceof Number) && !isNumeric(value)) {
                    errors.add(path + " 应为数字，实际: " + value);
                }
            }
            case BOOLEAN -> {
                if (!(value instanceof Boolean) && !"true".equalsIgnoreCase(String.valueOf(value))
                        && !"false".equalsIgnoreCase(String.valueOf(value))) {
                    errors.add(path + " 应为布尔值(true/false)，实际: " + value);
                }
            }
            case LIST -> {
                if (!(value instanceof List<?> list)) {
                    errors.add(path + " 应为数组，实际: " + value);
                    return;
                }
                ParamSpec item = spec.itemSpec();
                if (item == null) return;
                for (int k = 0; k < list.size(); k++) {
                    validateParam(item, list.get(k), path + "[" + k + "]", errors);
                }
            }
            case OBJECT -> {
                if (!(value instanceof Map<?, ?> map)) {
                    errors.add(path + " 应为对象，实际: " + value);
                    return;
                }
                @SuppressWarnings("unchecked")
                Map<String, Object> m = (Map<String, Object>) map;
                for (ParamSpec field : spec.fields()) {
                    validateParam(field, m.containsKey(field.name()) ? m.get(field.name()) : MISSING,
                            path + "." + field.name(), errors);
                }
            }
            case STRING -> { /* 任意标量字符串，无需额外校验 */ }
        }
    }

    private static boolean isNumeric(Object o) {
        if (!(o instanceof String s)) return false;
        try { Double.parseDouble(s.trim()); return true; } catch (Exception e) { return false; }
    }

    private List<String> registeredOps() {
        List<String> ops = new ArrayList<>();
        for (Operator o : operators.all()) ops.add(o.op());
        return ops;
    }

    /** 便于诊断：列出全部已注册因子 key。 */
    public Map<String, String> knownFactors() {
        Map<String, String> m = new LinkedHashMap<>();
        for (Factor f : factors.all()) m.put(f.key(), f.describe().label());
        return m;
    }
}
