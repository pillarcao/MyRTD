package com.myrtd.infra.messaging;

import java.util.Map;

/**
 * 标准化事件信封。接入层把异构数据源（MES/EAP/...）统一转换为该结构，
 * 在 {@link MessageBus} 上流动，并可被 {@code EventStore} 归档。
 *
 * @param eventId       全局唯一事件 ID（幂等去重用）
 * @param type          事件类型，如 EQ_STATE / WIP_MOVE / HOLD_RELEASE / RETICLE / CONFIG
 * @param topic         逻辑主题（与 MessageBus 后端的队列/topic 映射）
 * @param area          工序区，如 PHOTO / ETCH —— 归档 scope 与保序的关键维度
 * @param equipmentId   关联设备（可空）；保序按 equipmentId 分区
 * @param occurredAt    事件发生时间（epoch millis，由源系统打戳，回放时用）
 * @param schemaVersion 负载 schema 版本，便于演进兼容
 * @param payload       事件负载（标准化后的键值；序列化为 JSON 落库）
 */
public record EventEnvelope(
        String eventId,
        String type,
        String topic,
        String area,
        String equipmentId,
        long occurredAt,
        int schemaVersion,
        Map<String, Object> payload
) {
    public EventEnvelope {
        if (eventId == null || eventId.isBlank()) {
            throw new IllegalArgumentException("eventId must not be blank");
        }
        if (topic == null || topic.isBlank()) {
            throw new IllegalArgumentException("topic must not be blank");
        }
        payload = payload == null ? Map.of() : Map.copyOf(payload);
    }
}
