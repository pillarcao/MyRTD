package com.myrtd.app;

import com.myrtd.engine.rule.RtdRule;
import com.myrtd.engine.rule.RuleParser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/** 从 rtd_rule 表读派工规则，经 {@link RuleParser} 解析为 {@link RtdRule}。 */
@Repository
public class JdbcRuleRepository {

    private final JdbcTemplate jdbc;
    private final RuleParser parser;

    public JdbcRuleRepository(JdbcTemplate jdbc, RuleParser parser) {
        this.jdbc = jdbc;
        this.parser = parser;
    }

    /** 取某工序区生效的规则（启用、版本最高的一条）。 */
    public Optional<RtdRule> findEnabledForArea(String area) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, scope_level, scope_target, trigger_type, pipeline_json " +
                "FROM rtd_rule WHERE scope_level = 'area' AND scope_target = ? AND enabled = TRUE " +
                "ORDER BY version DESC LIMIT 1", area);
        if (rows.isEmpty()) return Optional.empty();
        Map<String, Object> r = lower(rows.get(0));
        return Optional.of(parser.parseRule(
                str(r.get("id")), str(r.get("scope_level")), str(r.get("scope_target")),
                str(r.get("trigger_type")), str(r.get("pipeline_json"))));
    }

    private static Map<String, Object> lower(Map<String, Object> row) {
        java.util.Map<String, Object> m = new java.util.LinkedHashMap<>();
        row.forEach((k, v) -> m.put(k.toLowerCase(), v));
        return m;
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }
}
