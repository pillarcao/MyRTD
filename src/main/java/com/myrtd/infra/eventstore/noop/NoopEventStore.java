package com.myrtd.infra.eventstore.noop;

import com.myrtd.infra.eventstore.EventQuery;
import com.myrtd.infra.eventstore.EventStore;
import com.myrtd.infra.messaging.EventEnvelope;

import java.util.stream.Stream;

/**
 * 归档关闭时的占位实现。append 丢弃事件，replay 抛异常提示需先开启归档。
 * 当 {@code myrtd.infrastructure.event-store.enabled=false} 时装配此实现。
 */
public class NoopEventStore implements EventStore {

    @Override
    public boolean isArchivingEnabled(String area) {
        return false;
    }

    @Override
    public void append(EventEnvelope event) {
        // no-op：归档未开启，事件仅实时投递不落库
    }

    @Override
    public Stream<EventEnvelope> replay(EventQuery query) {
        throw new IllegalStateException(
                "回放不可用：事件归档未开启。请配置 myrtd.infrastructure.event-store.enabled=true 并为该工序区开启 archive");
    }

    @Override
    public String backend() {
        return "noop";
    }
}
