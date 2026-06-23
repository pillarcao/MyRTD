package com.myrtd.app;

import com.myrtd.engine.rule.RtdRule;
import com.myrtd.engine.rule.RuleParser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.LinkedHashMap;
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

    /** 全部规则（管理界面列表用），按工序区+版本排序。返回原始行（含 version/enabled/updated_at）。 */
    public List<Map<String, Object>> findAllRows() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> row : jdbc.queryForList(
                "SELECT id, scope_level, scope_target, trigger_type, pipeline_json, version, enabled, updated_at " +
                "FROM rtd_rule ORDER BY scope_target, id")) {
            out.add(lower(row));
        }
        return out;
    }

    /** 按 id 取单条规则原始行。 */
    public Optional<Map<String, Object>> findRowById(String id) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, scope_level, scope_target, trigger_type, pipeline_json, version, enabled, updated_at " +
                "FROM rtd_rule WHERE id = ?", id);
        return rows.isEmpty() ? Optional.empty() : Optional.of(lower(rows.get(0)));
    }

    /**
     * 保存规则（UPSERT）：新建则 version=1；已存在则覆盖 pipeline 并 version+1。
     * 派工时按"启用、版本最高"取规则，故保存即生效（热加载，无需重启）。
     *
     * @return 保存后的新版本号
     */
    public int save(String id, String scopeLevel, String scopeTarget,
                    String trigger, String pipelineJson, boolean enabled) {
        Optional<Map<String, Object>> existing = findRowById(id);
        Timestamp now = new Timestamp(System.currentTimeMillis());
        if (existing.isEmpty()) {
            jdbc.update(
                "INSERT INTO rtd_rule (id, scope_level, scope_target, trigger_type, pipeline_json, version, enabled, updated_at) " +
                "VALUES (?,?,?,?,?,?,?,?)",
                id, scopeLevel, scopeTarget, trigger, pipelineJson, 1, enabled, now);
            return 1;
        }
        int newVersion = ((Number) existing.get().get("version")).intValue() + 1;
        jdbc.update(
            "UPDATE rtd_rule SET scope_level=?, scope_target=?, trigger_type=?, pipeline_json=?, " +
            "version=?, enabled=?, updated_at=? WHERE id=?",
            scopeLevel, scopeTarget, trigger, pipelineJson, newVersion, enabled, now, id);
        return newVersion;
    }

    /** 启用/停用一条规则。 */
    public void setEnabled(String id, boolean enabled) {
        jdbc.update("UPDATE rtd_rule SET enabled=?, updated_at=? WHERE id=?",
                enabled, new Timestamp(System.currentTimeMillis()), id);
    }

    private static Map<String, Object> lower(Map<String, Object> row) {
        Map<String, Object> m = new LinkedHashMap<>();
        row.forEach((k, v) -> m.put(k.toLowerCase(), v));
        return m;
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }
}
