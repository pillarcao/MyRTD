package com.myrtd.infra.messaging;

/**
 * 消息传输抽象。引擎只依赖此接口，不绑定具体中间件。
 * 后端可插拔：IBM MQ / Kafka / RabbitMQ ——切换后端不改业务代码。
 *
 * <p>职责仅为"实时投递"。是否长期保留事件由下游可选的 {@code EventStore} 决定，
 * 二者解耦（见 architecture.md §3.2 / §3.3.1）。
 *
 * <p>保序约定：同一 {@link EventEnvelope#equipmentId()} 的事件按发生顺序投递
 * （IBM MQ 用顺序队列 / Kafka 用分区键）。
 */
public interface MessageBus {

    /** 发布一条事件到指定 topic。实现需保证同设备事件保序。 */
    void publish(String topic, EventEnvelope event);

    /**
     * 订阅某 topic。返回的 {@link Subscription} 用于取消订阅。
     * handler 抛出异常时的重试/死信策略由实现决定。
     */
    Subscription subscribe(String topic, MessageHandler handler);

    /** 后端标识，如 "ibmmq" / "kafka"，用于日志与健康检查。 */
    String backend();
}
