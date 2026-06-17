package com.myrtd.app;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.myrtd.engine.StateQuery;
import com.myrtd.engine.StateView;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 读 H2/PostgreSQL 的状态视图实现（生产形态）。
 * 把行映射为引擎期望的属性：键统一小写、JSON 列解析为 List、时间戳转 epoch millis。
 * 引擎与规则对底层是 H2 还是 PostgreSQL 无感知——StateView 抽象的价值所在。
 */
@Component
public class JdbcStateView implements StateView {

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper = new ObjectMapper();

    /** 动态查询安全白名单：仅允许的数据源、列、比较算子（防 SQL 注入）。 */
    private static final Set<String> ALLOWED_SOURCES = Set.of("lot");
    private static final Set<String> LOT_COLUMNS = Set.of(
            "lot_id", "area", "step", "recipe", "required_reticle", "wip_state",
            "q_time_remaining", "q_time_window", "cr", "hot_lot", "kitted",
            "fifo_time", "lot_type", "lot_cat", "data_quality", "updated_at");
    private static final Set<String> ALLOWED_OPS = Set.of("=", "!=", "<>", "<", "<=", ">", ">=", "IN", "LIKE");

    public JdbcStateView(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Map<String, Object>> wipInArea(String area, List<String> wipStates) {
        if (wipStates.isEmpty()) return List.of();
        String placeholders = String.join(",", wipStates.stream().map(s -> "?").toList());
        String sql = "SELECT * FROM lot WHERE area = ? AND wip_state IN (" + placeholders + ")";
        Object[] args = new Object[wipStates.size() + 1];
        args[0] = area;
        for (int i = 0; i < wipStates.size(); i++) args[i + 1] = wipStates.get(i);
        return rows(sql, args);
    }

    @Override
    public List<Map<String, Object>> query(StateQuery q, String area) {
        return q.isRaw() ? rawQuery(q.sql(), area) : structuredQuery(q, area);
    }

    /** 结构化模式：把 source + where 条件拼成参数化 SQL（列/源白名单），自动按 area 收口。 */
    private List<Map<String, Object>> structuredQuery(StateQuery q, String area) {
        String source = q.source() == null ? "" : q.source().trim().toLowerCase();
        if (source.isEmpty() || "area_wip".equals(source)) source = "lot";   // 兼容旧标签
        if (!ALLOWED_SOURCES.contains(source)) {
            throw new IllegalArgumentException("不允许的数据源: " + q.source() + "（仅 " + ALLOWED_SOURCES + "）");
        }
        List<String> clauses = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        clauses.add("area = ?");                 // RTD 决策按工序区收口
        args.add(area);
        for (StateQuery.Condition c : q.where() == null ? List.<StateQuery.Condition>of() : q.where()) {
            String col = c.column() == null ? "" : c.column().trim().toLowerCase();
            if (!LOT_COLUMNS.contains(col)) {
                throw new IllegalArgumentException("不允许的列: " + c.column() + "（见 lot 表列白名单）");
            }
            String op = normalizeOp(c.op());
            if ("IN".equals(op)) {
                List<?> vals = c.value() instanceof List<?> l ? l : List.of(c.value());
                if (vals.isEmpty()) continue;
                clauses.add(col + " IN (" + String.join(",", Collections.nCopies(vals.size(), "?")) + ")");
                args.addAll(vals);
            } else {
                clauses.add(col + " " + op + " ?");
                args.add(c.value());
            }
        }
        String sql = "SELECT * FROM " + source + " WHERE " + String.join(" AND ", clauses);
        return rows(sql, args.toArray());
    }

    /** 原生模式：仅允许单条 SELECT；支持 {@code :area} 占位符绑定当前工序区。 */
    private List<Map<String, Object>> rawQuery(String raw, String area) {
        String sql = raw.trim();
        if (sql.endsWith(";")) sql = sql.substring(0, sql.length() - 1).trim();
        if (!sql.toLowerCase().startsWith("select ")) {
            throw new IllegalArgumentException("仅允许 SELECT 查询");
        }
        if (sql.contains(";")) {
            throw new IllegalArgumentException("不允许多条语句（检测到 ; ）");
        }
        List<Object> args = new ArrayList<>();
        StringBuilder bound = new StringBuilder();
        int i = 0;
        while (i < sql.length()) {
            if (sql.startsWith(":area", i)) { bound.append('?'); args.add(area); i += 5; }
            else { bound.append(sql.charAt(i)); i++; }
        }
        return rows(bound.toString(), args.toArray());
    }

    private static String normalizeOp(String op) {
        String o = op == null ? "=" : op.trim().toUpperCase();
        if ("==".equals(o)) o = "=";
        if (!ALLOWED_OPS.contains(o)) {
            throw new IllegalArgumentException("不允许的比较算子: " + op);
        }
        return o;
    }

    /** 执行查询并标准化行（列名小写、fifo_time → epoch millis）。 */
    private List<Map<String, Object>> rows(String sql, Object[] args) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> row : jdbc.queryForList(sql, args)) {
            Map<String, Object> m = normalize(row);
            Object fifo = m.get("fifo_time");
            if (fifo instanceof Timestamp ts) m.put("fifo_time", ts.getTime());
            out.add(m);
        }
        return out;
    }

    @Override
    public Map<String, Object> equipment(String equipmentId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM equipment WHERE eq_id = ?", equipmentId);
        if (rows.isEmpty()) return null;
        Map<String, Object> m = normalize(rows.get(0));
        m.put("mounted_reticles", parseJsonArray(m.get("mounted_reticles")));
        m.put("qual_recipes", parseJsonArray(m.get("qual_recipes")));
        return m;
    }

    @Override
    public int wipCount(String area) {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM lot WHERE area = ?", Integer.class, area);
        return n == null ? 0 : n;
    }

    /** 列名统一小写，屏蔽 H2/PostgreSQL 的标识符大小写差异。 */
    private static Map<String, Object> normalize(Map<String, Object> row) {
        Map<String, Object> m = new LinkedHashMap<>();
        row.forEach((k, v) -> m.put(k.toLowerCase(), v));
        return m;
    }

    /** 把 JSON 数组文本解析为 List（mounted_reticles / qual_recipes）。 */
    private List<?> parseJsonArray(Object json) {
        if (json == null) return List.of();
        try {
            return mapper.readValue(String.valueOf(json), List.class);
        } catch (Exception e) {
            return List.of();
        }
    }
}
