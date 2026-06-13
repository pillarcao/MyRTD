package com.myrtd.app;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.myrtd.engine.StateView;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 读 H2/PostgreSQL 的状态视图实现（生产形态）。
 * 把行映射为引擎期望的属性：键统一小写、JSON 列解析为 List、时间戳转 epoch millis。
 * 引擎与规则对底层是 H2 还是 PostgreSQL 无感知——StateView 抽象的价值所在。
 */
@Component
public class JdbcStateView implements StateView {

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper = new ObjectMapper();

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

        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> row : jdbc.queryForList(sql, args)) {
            Map<String, Object> m = normalize(row);
            // fifo_time: TIMESTAMP → epoch millis（供 FifoTimeFactor）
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
