package com.myrtd.infra.eventstore;

import com.myrtd.infra.config.InfrastructureProperties;
import com.myrtd.infra.messaging.EventEnvelope;

/**
 * 归档桥接：站在 MessageBus 与 EventStore 之间，按工序区 scope 配置决定是否归档。
 * 这是"传输与归档解耦"的落点——MessageBus 只管投递，是否落库由这里依据配置裁决。
 *
 * <p>典型用法：将 {@link #onEvent} 注册为各 topic 的旁路消费者（与决策引擎并行消费）。
 */
public class EventArchiver {

    private final EventStore store;
    private final InfrastructureProperties.EventStore config;

    public EventArchiver(EventStore store, InfrastructureProperties.EventStore config) {
        this.store = store;
        this.config = config;
    }

    /** 旁路消费 MessageBus 上的事件，按配置裁决是否归档。 */
    public void onEvent(EventEnvelope event) {
        if (!config.enabled()) {
            return;
        }
        InfrastructureProperties.AreaPolicy policy = config.policyFor(event.area());
        if (!policy.archive()) {
            return;
        }
        if (!sampled(event, policy.sampling())) {
            return;
        }
        store.append(event);
    }

    /** 基于 eventId 哈希的确定性采样，避免随机性破坏可重现性。 */
    private boolean sampled(EventEnvelope event, double rate) {
        if (rate >= 1.0) {
            return true;
        }
        int bucket = Math.floorMod(event.eventId().hashCode(), 100);
        return bucket < (int) Math.round(rate * 100);
    }
}
