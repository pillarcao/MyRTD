package com.myrtd.engine.factor;

/**
 * 因子值类型，供配置 UI 决定如何渲染该因子的输入/比较控件。
 * {@code BOOLEAN} 指布尔语义（部分因子以 1/0 表达，如 mask_match / hot_lot）。
 */
public enum ValueType {
    BOOLEAN,
    NUMBER,
    STRING,
    ENUM
}
