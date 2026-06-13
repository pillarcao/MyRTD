package com.myrtd.infra.eventstore;

import java.util.List;

/**
 * 回放查询条件。
 *
 * @param area      工序区（必填，回放粒度）
 * @param fromMillis 起始时间（epoch millis，含）
 * @param toMillis   结束时间（epoch millis，含）
 * @param types     事件类型过滤（空=全部）
 */
public record EventQuery(
        String area,
        long fromMillis,
        long toMillis,
        List<String> types
) {
    public EventQuery {
        if (area == null || area.isBlank()) {
            throw new IllegalArgumentException("area must not be blank");
        }
        if (toMillis < fromMillis) {
            throw new IllegalArgumentException("toMillis must be >= fromMillis");
        }
        types = types == null ? List.of() : List.copyOf(types);
    }
}
