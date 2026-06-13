package com.myrtd.engine;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * 派工候选行。在 List→Filter→Sort... 管道中流动并被逐级丰富。
 * <ul>
 *   <li>{@code attributes} —— LIST 算子从状态层取出的原始字段（recipe、q_time 等）。</li>
 *   <li>{@code factorValues} —— DERIVE 算子计算出的因子值缓存（供 Filter/Sort/Group 复用）。</li>
 *   <li>{@code tags} —— 软 Filter 打的标签（如 UNMATCHED），用于分区/追溯。</li>
 *   <li>{@code rank} —— SORT 后的名次。</li>
 * </ul>
 */
public final class Candidate {

    private final String lotId;
    private final Map<String, Object> attributes;
    private final Map<String, Object> factorValues = new HashMap<>();
    private final Set<String> tags = new LinkedHashSet<>();
    private int rank = -1;

    public Candidate(String lotId, Map<String, Object> attributes) {
        this.lotId = lotId;
        this.attributes = new HashMap<>(attributes == null ? Map.of() : attributes);
    }

    public String lotId() { return lotId; }

    public Object attr(String key) { return attributes.get(key); }

    public Object factor(String key) { return factorValues.get(key); }

    public void putFactor(String key, Object value) { factorValues.put(key, value); }

    public Map<String, Object> factorValues() { return Map.copyOf(factorValues); }

    public void tag(String tag) { tags.add(tag); }

    public boolean hasTag(String tag) { return tags.contains(tag); }

    public Set<String> tags() { return Set.copyOf(tags); }

    public int rank() { return rank; }

    public void rank(int rank) { this.rank = rank; }
}
