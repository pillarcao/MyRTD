package com.myrtd.engine.operator;

import java.util.List;

/**
 * 算子元数据：对外自描述"这个算子做什么、接受哪些参数"，
 * 供配置 UI 按 {@link #params} 动态生成表单、供规则校验器核对配置。
 *
 * @param op          算子类型标识（与 {@link Operator#op()} 一致）
 * @param label       中文显示名
 * @param description 一句话职责说明
 * @param params      参数规格列表
 */
public record OperatorMeta(
        String op,
        String label,
        String description,
        List<ParamSpec> params
) {}
