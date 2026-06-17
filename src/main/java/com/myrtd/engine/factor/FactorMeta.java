package com.myrtd.engine.factor;

import java.util.List;
import java.util.Set;

/**
 * 因子元数据：对外自描述"这个因子是什么、能被哪些算子消费"，
 * 供配置 UI 渲染因子目录、供规则校验器核对引用。
 *
 * @param key            因子唯一 key（与 {@link Factor#key()} 一致）
 * @param label          中文显示名
 * @param description    一句话说明（含取值口径/方向）
 * @param category       分类（见 {@link FactorCategory}）
 * @param valueType      值类型（见 {@link ValueType}）
 * @param higherIsBetter 排序方向提示：true=值越大越优先；false=越小越优先；null=无方向
 * @param usableBy       可消费该因子的算子 op 集合（如 FILTER/SORT/GROUP/DERIVE）
 */
public record FactorMeta(
        String key,
        String label,
        String description,
        FactorCategory category,
        ValueType valueType,
        Boolean higherIsBetter,
        Set<String> usableBy
) {

    /** 便捷构造：按"算子 op 可变参数"声明 usableBy。 */
    public static FactorMeta of(String key, String label, String description,
                                FactorCategory category, ValueType valueType,
                                Boolean higherIsBetter, String... usableBy) {
        return new FactorMeta(key, label, description, category, valueType,
                higherIsBetter, Set.copyOf(List.of(usableBy)));
    }
}
