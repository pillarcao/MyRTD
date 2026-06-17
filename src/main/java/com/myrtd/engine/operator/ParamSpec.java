package com.myrtd.engine.operator;

import java.util.List;

/**
 * 算子的一个配置参数的规格（可递归，描述嵌套 LIST/OBJECT）。
 * 这是配置 UI 动态生成表单、规则校验器核对参数的依据。
 *
 * @param name         配置字段名（对应规则 JSON 里的 key）
 * @param label        中文显示名
 * @param type         参数类型（见 {@link ParamType}）
 * @param required     是否必填
 * @param defaultValue 默认值（可为 null）
 * @param enumValues   当 type=ENUM 时的合法取值；否则为空
 * @param itemSpec     当 type=LIST 时，描述元素的规格；否则为 null
 * @param fields       当 type=OBJECT 时，描述各子字段；否则为空
 * @param description  说明
 */
public record ParamSpec(
        String name,
        String label,
        ParamType type,
        boolean required,
        Object defaultValue,
        List<String> enumValues,
        ParamSpec itemSpec,
        List<ParamSpec> fields,
        String description
) {

    /** 标量参数（STRING/NUMBER/BOOLEAN/FACTOR_REF）。 */
    public static ParamSpec scalar(String name, String label, ParamType type,
                                   boolean required, Object defaultValue, String description) {
        return new ParamSpec(name, label, type, required, defaultValue,
                List.of(), null, List.of(), description);
    }

    /** 枚举参数。 */
    public static ParamSpec enumOf(String name, String label, boolean required,
                                   Object defaultValue, List<String> enumValues, String description) {
        return new ParamSpec(name, label, ParamType.ENUM, required, defaultValue,
                enumValues, null, List.of(), description);
    }

    /** 列表参数，元素形态由 {@code itemSpec} 描述。 */
    public static ParamSpec list(String name, String label, boolean required,
                                 ParamSpec itemSpec, String description) {
        return new ParamSpec(name, label, ParamType.LIST, required, null,
                List.of(), itemSpec, List.of(), description);
    }

    /** 对象参数，子字段由 {@code fields} 描述。 */
    public static ParamSpec object(String name, String label, boolean required,
                                   List<ParamSpec> fields, String description) {
        return new ParamSpec(name, label, ParamType.OBJECT, required, null,
                List.of(), null, fields, description);
    }
}
