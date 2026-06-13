package com.myrtd.engine.operator.impl;

import com.myrtd.engine.Candidate;
import com.myrtd.engine.DispatchContext;
import com.myrtd.engine.operator.Operator;

import java.util.List;
import java.util.Map;

/**
 * SELECT/LIMIT 算子。从已排序候选中选取。
 * config:
 * <pre>
 * { "mode": "TOP_N", "n": 5 }       // 取前 N（单 lot 派工）
 * { "mode": "FILL_BATCH" }          // 凑满一批（批处理设备，配合 GROUP）
 * </pre>
 */
public class SelectOp implements Operator {

    @Override
    public String op() {
        return "SELECT";
    }

    @Override
    public List<Candidate> apply(List<Candidate> in, Map<String, Object> config, DispatchContext ctx) {
        String mode = (String) config.getOrDefault("mode", "TOP_N");

        if ("FILL_BATCH".equalsIgnoreCase(mode)) {
            // TODO: 取排名最高的 batch 分组(GroupOp 打的 batch:<key> 标签)，
            //       按 maxBatch 截断凑成一批返回。此处先透传占位。
            return in;
        }

        int n = ((Number) config.getOrDefault("n", 5)).intValue();
        return in.size() <= n ? in : List.copyOf(in.subList(0, n));
    }
}
