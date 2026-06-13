package com.myrtd.infra.messaging.ibmmq;

import com.myrtd.infra.messaging.EventEnvelope;
import com.myrtd.infra.messaging.MessageBus;
import com.myrtd.infra.messaging.MessageHandler;
import com.myrtd.infra.messaging.Subscription;

/**
 * IBM MQ 后端实现骨架。生产实现接 IBM MQ JMS 客户端：
 * <ul>
 *   <li>publish: 发送到与 topic 映射的队列；用 equipmentId 作分组保序（顺序队列/消息分组）。</li>
 *   <li>subscribe: 建立 JMS MessageListener；失败重试 + 死信队列（DLQ）。</li>
 * </ul>
 * 注意：IBM MQ 不提供原生重放，长期保留交由可选的 EventStore（见 architecture.md §4 选型权衡）。
 */
public class IbmMqMessageBus implements MessageBus {

    // TODO: 注入 JMS ConnectionFactory / JmsTemplate（spring-jms + com.ibm.mq.allclient）

    @Override
    public void publish(String topic, EventEnvelope event) {
        throw new UnsupportedOperationException("TODO: 经 JMS 发送到 IBM MQ 队列，按 equipmentId 分组保序");
    }

    @Override
    public Subscription subscribe(String topic, MessageHandler handler) {
        throw new UnsupportedOperationException("TODO: 注册 JMS MessageListener，配置重试与 DLQ");
    }

    @Override
    public String backend() {
        return "ibmmq";
    }
}
