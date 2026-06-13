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

    private static Object normalize(Object o) {
        if (o instanceof Number n) return n.doubleValue();
        if (o instanceof String s) {
            String t = s.trim();
            if ("true".equalsIgnoreCase(t)) return Boolean.TRUE;
            if ("false".equalsIgnoreCase(t)) return Boolean.FALSE;
        }
        return o;
    }

    private static double asDouble(Object o) {
        if (o instanceof Number n) return n.doubleValue();
        if (o instanceof String s) return Double.parseDouble(s.trim());
        throw new IllegalArgumentException("无法转为数值进行比较: " + o);
    }
}
