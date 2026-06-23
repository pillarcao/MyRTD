package com.myrtd.infra.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * 基础设施可配置项，绑定 application.yml 下的 {@code myrtd.infrastructure.*}。
 * 对应 architecture.md §4.1。把消息传输、事件归档、回放都做成可配置能力。
 */
@ConfigurationProperties(prefix = "myrtd.infrastructure")
public record InfrastructureProperties(
        MessageBus messageBus,
        EventStore eventStore,
        Simulation simulation
) {

    public InfrastructureProperties {
        if (messageBus == null) messageBus = new MessageBus("ibmmq", "per-equipment");
        if (eventStore == null) eventStore = new EventStore(false, "none", List.of());
        if (simulation == null) simulation = new Simulation(false);
    }

    /** 消息传输后端配置。 */
    public record MessageBus(
            String backend,    // ibmmq | kafka | rabbitmq
            String ordering    // per-equipment 等保序策略
    ) {}

    /** 事件归档配置。enabled=false 时整体禁用归档与回放。 */
    public record EventStore(
            boolean enabled,
            String backend,            // timescaledb | clickhouse | file | none
            List<AreaPolicy> scope     // 按工序区的归档策略
    ) {
        public EventStore {
            scope = scope == null ? List.of() : List.copyOf(scope);
        }

        /** 解析某工序区的归档策略：精确匹配优先，否则回退 DEFAULT，再否则视为不归档。 */
        public AreaPolicy policyFor(String area) {
            AreaPolicy fallback = null;
            for (AreaPolicy p : scope) {
                if (p.area().equalsIgnoreCase(area)) return p;
                if ("DEFAULT".equalsIgnoreCase(p.area())) fallback = p;
            }
            return fallback != null ? fallback : new AreaPolicy(area, false, 0, 1.0);
        }
    }

    /**
     * 单工序区归档策略。
     *
     * @param area          工序区名
     * @param archive       是否归档
     * @param retentionDays 保留天数
     * @param sampling      采样率 0~1（1.0=全量）
     */
    public record AreaPolicy(
            String area,
            boolean archive,
            int retentionDays,
            double sampling
    ) {
        public AreaPolicy {
            if (sampling <= 0 || sampling > 1.0) sampling = 1.0;
        }
    }

    /** 仿真/回放开关；实际可用性还取决于 eventStore.enabled 及该区是否归档。 */
    public record Simulation(boolean enabled) {}
}
