package com.myrtd.demo;

import com.myrtd.engine.StateQuery;
import com.myrtd.engine.StateView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * POC 用内存状态视图，数据与 resources/data.sql 的光刻场景一致。
 * 生产环境替换为读 H2/PostgreSQL 的 JDBC 实现（schema 见 resources/schema.sql），
 * 引擎与规则无需任何改动——这正是 StateView 抽象的意义。
 */
public class InMemoryStateView implements StateView {

    private final List<Map<String, Object>> lots = new ArrayList<>();
    private final Map<String, Map<String, Object>> equipment = new LinkedHashMap<>();

    public InMemoryStateView() {
        equipment.put("SCANNER-03", eq("SCANNER-03", "PHOTO", "IDLE", List.of("MASK-A12")));

        lots.add(lot("LOT0231", "MASK-A12", 42,  240, 0.85, false, "PRODUCTION",  "LOGIC"));
        lots.add(lot("LOT0188", "MASK-A12", 88,  240, 0.91, false, "PRODUCTION",  "MEMORY"));
        lots.add(lot("LOT0299", "MASK-A12", 120, 240, 1.10, false, "ENGINEERING", "LOGIC"));
        lots.add(lot("LOT0305", "MASK-B07", 15,  240, 0.60, true,  "PRODUCTION",  "LOGIC"));   // 急单, 需换罩, Q-time 紧
        lots.add(lot("LOT0210", "MASK-C01", 200, 240, 1.30, false, "QUAL",        "ANALOG")); // 需换罩, 不急
    }

    @Override
    public List<Map<String, Object>> wipInArea(String area, List<String> wipStates) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> l : lots) {
            if (area.equals(l.get("area")) && wipStates.contains(l.get("wip_state"))) {
                out.add(l);
            }
        }
        return out;
    }

    @Override
    public Map<String, Object> equipment(String equipmentId) {
        return equipment.get(equipmentId);
    }

    @Override
    public int wipCount(String area) {
        return (int) lots.stream().filter(l -> area.equals(l.get("area"))).count();
    }

    /** 内存版动态查询：支持结构化条件过滤；原生 SQL 在无库环境下不支持。 */
    @Override
    public List<Map<String, Object>> query(StateQuery q, String area) {
        if (q.isRaw()) {
            throw new UnsupportedOperationException("内存状态视图不支持原生 SQL；请用结构化条件，或切换到 JDBC 状态层");
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> l : lots) {
            if (!area.equals(l.get("area"))) continue;
            boolean keep = true;
            for (StateQuery.Condition c : q.where() == null ? List.<StateQuery.Condition>of() : q.where()) {
                if (!matches(l.get(c.column()), c.op(), c.value())) { keep = false; break; }
            }
            if (keep) out.add(l);
        }
        return out;
    }

    private static boolean matches(Object actual, String op, Object expected) {
        String o = op == null ? "=" : op.trim().toUpperCase();
        if ("IN".equals(o)) {
            List<?> vals = expected instanceof List<?> l ? l : List.of(expected);
            return vals.stream().anyMatch(v -> String.valueOf(v).equals(String.valueOf(actual)));
        }
        if ("LIKE".equals(o)) {
            return String.valueOf(actual).contains(String.valueOf(expected).replace("%", ""));
        }
        if ("=".equals(o) || "==".equals(o)) return String.valueOf(actual).equals(String.valueOf(expected));
        if ("!=".equals(o) || "<>".equals(o)) return !String.valueOf(actual).equals(String.valueOf(expected));
        double a = num(actual), e = num(expected);
        return switch (o) {
            case "<" -> a < e; case "<=" -> a <= e; case ">" -> a > e; case ">=" -> a >= e;
            default -> true;
        };
    }

    private static double num(Object o) {
        if (o instanceof Number n) return n.doubleValue();
        try { return Double.parseDouble(String.valueOf(o)); } catch (Exception e) { return Double.NaN; }
    }

    private static Map<String, Object> eq(String id, String area, String state, List<String> mounted) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("eq_id", id);
        m.put("area", area);
        m.put("state", state);
        m.put("mounted_reticles", mounted);
        return m;
    }

    private static Map<String, Object> lot(String id, String reticle, double qRem, double qWin, double cr,
                                           boolean hot, String lotType, String lotCat) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("lot_id", id);
        m.put("area", "PHOTO");
        m.put("wip_state", "WAITING");
        m.put("required_reticle", reticle);
        m.put("q_time_remaining", qRem);
        m.put("q_time_window", qWin);
        m.put("cr", cr);
        m.put("hot_lot", hot);
        m.put("lot_type", lotType);
        m.put("lot_cat", lotCat);
        return m;
    }
}
