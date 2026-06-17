package com.myrtd.engine.rule;

import java.util.List;

/**
 * 规则校验结果。{@code errors} 非空即视为不可保存/不可上线。
 * {@code warnings} 不阻断，但提示业务可能的配置问题（如管道首步非 LIST）。
 *
 * @param valid    是否通过（errors 为空）
 * @param errors   阻断性错误（中文，含步骤定位）
 * @param warnings 非阻断提示
 */
public record RuleValidation(
        boolean valid,
        List<String> errors,
        List<String> warnings
) {
    public static RuleValidation of(List<String> errors, List<String> warnings) {
        return new RuleValidation(errors.isEmpty(), List.copyOf(errors), List.copyOf(warnings));
    }
}
