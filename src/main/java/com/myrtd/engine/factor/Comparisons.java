package com.myrtd.engine.factor;

import java.util.Objects;

/** Filter 谓词用的通用比较器，支持 == != &lt; &lt;= &gt; &gt;= 。 */
public final class Comparisons {

    private Comparisons() {}

    public static boolean compare(Object actual, String op, Object expected) {
        return switch (op) {
            case "==" -> Objects.equals(normalize(actual), normalize(expected));
            case "!=" -> !Objects.equals(normalize(actual), normalize(expected));
            case "<"  -> asDouble(actual) <  asDouble(expected);
            case "<=" -> asDouble(actual) <= asDouble(expected);
            case ">"  -> asDouble(actual) >  asDouble(expected);
            case ">=" -> asDouble(actual) >= asDouble(expected);
            default -> throw new IllegalArgumentException("不支持的比较算子: " + op);
        };
    }

    /**
     * 归一化以统一布尔/数值的相等比较：true↔1、false↔0，数值统一为 double。
     * 因子常以 1/0 表达布尔语义（如 mask_match），需与规则里的 true/false 等价比较。
     */
    private static Object normalize(Object o) {
        if (o instanceof Boolean b) return b ? 1.0 : 0.0;
        if (o instanceof Number n) return n.doubleValue();
        if (o instanceof String s) {
            String t = s.trim();
            if ("true".equalsIgnoreCase(t)) return 1.0;
            if ("false".equalsIgnoreCase(t)) return 0.0;
        }
        return o;
    }

    private static double asDouble(Object o) {
        if (o instanceof Number n) return n.doubleValue();
        if (o instanceof String s) return Double.parseDouble(s.trim());
        throw new IllegalArgumentException("无法转为数值进行比较: " + o);
    }
}
