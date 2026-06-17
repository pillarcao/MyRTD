package com.myrtd.engine.operator;

/**
 * 算子参数类型，描述一个配置字段期望的值形态，供配置 UI 渲染对应控件、供校验器核对。
 * <ul>
 *   <li>{@code STRING/NUMBER/BOOLEAN} —— 标量。</li>
 *   <li>{@code ENUM} —— 受限取值，配合 {@code enumValues}。</li>
 *   <li>{@code LIST} —— 数组，元素形态见 {@code itemSpec}。</li>
 *   <li>{@code OBJECT} —— 嵌套对象，字段见 {@code fields}。</li>
 *   <li>{@code FACTOR_REF} —— 取值须是因子目录中的某个因子 key。</li>
 * </ul>
 */
public enum ParamType {
    STRING,
    NUMBER,
    BOOLEAN,
    ENUM,
    LIST,
    OBJECT,
    FACTOR_REF
}
