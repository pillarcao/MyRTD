package com.myrtd.engine.operator;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** 算子注册表。新增算子是引擎级扩展（低频），由此注册。 */
public class OperatorRegistry {

    private final Map<String, Operator> operators = new ConcurrentHashMap<>();

    public void register(Operator operator) {
        operators.put(operator.op(), operator);
    }

    public Operator get(String op) {
        Operator o = operators.get(op);
        if (o == null) {
            throw new IllegalArgumentException("未注册的算子: " + op);
        }
        return o;
    }

    public boolean has(String op) {
        return operators.containsKey(op);
    }

    /** 全部已注册算子（供目录组装/枚举）。 */
    public Collection<Operator> all() {
        return List.copyOf(operators.values());
    }
}
