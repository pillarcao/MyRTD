package com.myrtd.mes;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * MES 适配器注册表。Spring 启动时自动收集所有 {@link MesAdapter} Bean，按 {@link MesAdapter#product()} 注册。
 * 接入新 MES：写一个 MesAdapter 的 @Component，即自动出现在此（零配置发现）。
 */
@Component
public class MesRegistry {

    private final Map<String, MesAdapter> adapters = new ConcurrentHashMap<>();

    public MesRegistry(List<MesAdapter> discovered) {
        for (MesAdapter a : discovered) adapters.put(a.product(), a);
    }

    public Optional<MesAdapter> get(String product) {
        return Optional.ofNullable(adapters.get(product));
    }

    /** 已接入的 MES 产品名列表（供前端选择/展示）。 */
    public List<String> products() {
        return adapters.keySet().stream().sorted().collect(Collectors.toList());
    }
}
