package com.myrtd.infra.config;

import com.myrtd.infra.eventstore.EventArchiver;
import com.myrtd.infra.eventstore.EventStore;
import com.myrtd.infra.eventstore.noop.NoopEventStore;
import com.myrtd.infra.messaging.MessageBus;
import com.myrtd.infra.messaging.ibmmq.IbmMqMessageBus;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 按配置装配基础设施 Bean。根据 {@code myrtd.infrastructure.*} 选择
 * MessageBus 后端与 EventStore 实现——切换实现不改业务代码。
 */
@Configuration
@EnableConfigurationProperties(InfrastructureProperties.class)
public class InfrastructureAutoConfig {

    @Bean
    public MessageBus messageBus(InfrastructureProperties props) {
        String backend = props.messageBus().backend();
        return switch (backend.toLowerCase()) {
            case "ibmmq" -> new IbmMqMessageBus();
            // case "kafka" -> new KafkaMessageBus(...);   // TODO
            // case "rabbitmq" -> new RabbitMqMessageBus(...);
            default -> throw new IllegalArgumentException("不支持的 messageBus 后端: " + backend);
        };
    }

    @Bean
    public EventStore eventStore(InfrastructureProperties props) {
        var cfg = props.eventStore();
        if (!cfg.enabled()) {
            return new NoopEventStore();
        }
        return switch (cfg.backend().toLowerCase()) {
            // case "timescaledb" -> new TimescaleEventStore(cfg, ...);  // TODO
            // case "clickhouse"  -> new ClickHouseEventStore(cfg, ...);
            // case "file"        -> new FileEventStore(cfg, ...);
            case "none" -> new NoopEventStore();
            default -> throw new IllegalArgumentException("不支持的 eventStore 后端: " + cfg.backend());
        };
    }

    @Bean
    public EventArchiver eventArchiver(EventStore eventStore, InfrastructureProperties props) {
        return new EventArchiver(eventStore, props.eventStore());
    }
}
