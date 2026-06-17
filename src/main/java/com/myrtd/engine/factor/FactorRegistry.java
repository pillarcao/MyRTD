package com.myrtd.engine.factor;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 因子注册表。因子以插件形式注册，引擎按 key 查找调用。
 * 新增派工诉求 → 多数情况只是注册一个新 Factor，引擎内核零改动（rule-model.md §0 扩展法则）。
 */
public class FactorRegistry {

    private final Map<String, Factor> factors = new ConcurrentHashMap<>();

    public void register(Factor factor) {
        if (factors.putIfAbsent(factor.key(), factor) != null) {
            throw new IllegalStateException("因子 key 重复注册: " + factor.key());
        }
    }

    public Factor get(String key) {
        Factor f = factors.get(key);
        if (f == null) {
            throw new IllegalArgumentException("未注册的因子: " + key);
        }
        return f;
    }

    public boolean has(String key) {
        return factors.containsKey(key);
    }

    /** 全部已注册因子（供目录组装/枚举）。 */
    public Collection<Factor> all() {
        return List.copyOf(factors.values());
    }
}
