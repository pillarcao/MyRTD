package com.myrtd.app;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.myrtd.engine.DispatchContext;
import com.myrtd.engine.factor.FactorRegistry;
import com.myrtd.engine.rule.Decision;
import com.myrtd.engine.rule.RtdRule;
import com.myrtd.engine.rule.RuleInterpreter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.util.Map;
import java.util.UUID;

/** 派工服务：取设备所在工序区生效规则 → 跑解释器 → 持久化决策追溯 → 返回决策。 */
@Service
public class DispatchService {

    private static final Logger log = LoggerFactory.getLogger(DispatchService.class);

    private final JdbcStateView stateView;
    private final JdbcRuleRepository ruleRepo;
    private final RuleInterpreter interpreter;
    private final FactorRegistry factors;
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper = new ObjectMapper();

    public DispatchService(JdbcStateView stateView, JdbcRuleRepository ruleRepo,
                           RuleInterpreter interpreter, FactorRegistry factors, JdbcTemplate jdbc) {
        this.stateView = stateView;
        this.ruleRepo = ruleRepo;
        this.interpreter = interpreter;
        this.factors = factors;
        this.jdbc = jdbc;
    }

    public Decision dispatch(String equipmentId) {
        Map<String, Object> eq = stateView.equipment(equipmentId);
        if (eq == null) {
            throw new IllegalArgumentException("设备不存在: " + equipmentId);
        }
        String area = String.valueOf(eq.get("area"));
        RtdRule rule = ruleRepo.findEnabledForArea(area)
                .orElseThrow(() -> new IllegalStateException("工序区无生效规则: " + area));

        String decisionId = UUID.randomUUID().toString();
        DispatchContext ctx = new DispatchContext(
                equipmentId, area, System.currentTimeMillis(), factors, stateView);

        Decision decision = interpreter.evaluate(rule, ctx, decisionId);
        persistTrace(decision);
        return decision;
    }

    /** 追溯落库（best-effort，失败不影响派工）。 */
    private void persistTrace(Decision d) {
        try {
            String chosen = d.recommended().map(c -> c.lotId()).orElse(null);
            jdbc.update(
                "INSERT INTO decision_trace (decision_id, eq_id, rule_id, ts, steps_json, candidates_json, chosen_lot_id) " +
                "VALUES (?,?,?,?,?,?,?)",
                d.trace().decisionId(), d.equipmentId(), d.ruleId(),
                new Timestamp(d.trace().ts()),
                mapper.writeValueAsString(d.trace().steps()),
                mapper.writeValueAsString(d.trace().candidates()),
                chosen);
        } catch (Exception e) {
            log.warn("决策追溯落库失败 decisionId={}: {}", d.trace().decisionId(), e.getMessage());
        }
    }
}
