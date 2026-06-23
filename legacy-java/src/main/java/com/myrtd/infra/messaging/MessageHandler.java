package com.myrtd.infra.messaging;

/** 事件消费回调。 */
@FunctionalInterface
public interface MessageHandler {
    void onEvent(EventEnvelope event);
}
