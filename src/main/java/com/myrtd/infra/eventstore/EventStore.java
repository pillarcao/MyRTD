package com.myrtd.infra.eventstore;

import com.myrtd.infra.messaging.EventEnvelope;

import java.util.stream.Stream;

/**
 * 事件归档与回放抽象。<b>可选能力</b>：仅当配置开启时才有实现生效
 * （见 architecture.md §3.3.1 / §4.1）。关闭时由 {@code NoopEventStore} 占位，
 * 系统照常实时派工，仅回放/仿真不可用。
 *
 * <p>后端可插拔：TimescaleDB / ClickHouse / 文件 / none。
 */
public interface EventStore {

    /** 该工序区是否启用了归档（由配置 scope 决定）。false 时 {@link #append} 应为 no-op。 */
    boolean isArchivingEnabled(String area);

    /** 追加归档一条事件。实现需按配置的采样率/保留策略处理。 */
    void append(EventEnvelope event);

    /**
     * 按查询条件回放历史事件，按 {@code occurredAt} 升序返回。
     * 供仿真/回测消费。Stream 需调用方关闭（try-with-resources）。
     */
    Stream<EventEnvelope> replay(EventQuery query);

    /** 后端标识，如 "timescaledb" / "noop"。 */
    String backend();
}
