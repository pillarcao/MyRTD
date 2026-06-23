package com.myrtd.app;

import com.myrtd.engine.DispatchContext;
import com.myrtd.engine.factor.FactorRegistry;
import com.myrtd.engine.rule.Decision;
import com.myrtd.engine.rule.RtdRule;
import com.myrtd.engine.rule.RuleInterpreter;
import com.myrtd.engine.trace.DecisionTrace;
import com.myrtd.mes.MesAdapter;
import com.myrtd.mes.MesEquipment;
import com.myrtd.mes.MesRegistry;
import com.myrtd.mes.MesStateView;
import com.myrtd.mes.waferview.WaferViewMesAdapter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * 经 MES 适配器派工：用所选 MES 的候选 + 原生选货规则（翻译为 RtdRule）在 RTD 引擎里跑一次决策。
 * 演示"旧 MES 逻辑零重配地在 RTD 中运行"，并让同一引擎可对接任意 MES（适配抽象层的价值）。
 */
@Service
public class MesDispatchService {

    private static final Logger log = LoggerFactory.getLogger(MesDispatchService.class);

    private final MesRegistry registry;
    private final RuleInterpreter interpreter;
    private final FactorRegistry factors;
    private final JdbcRuleRepository ruleRepo;
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper = new ObjectMapper();

    public MesDispatchService(MesRegistry registry, RuleInterpreter interpreter, FactorRegistry factors,
                              JdbcRuleRepository ruleRepo, JdbcTemplate jdbc) {
        this.registry = registry;
        this.interpreter = interpreter;
        this.factors = factors;
        this.ruleRepo = ruleRepo;
        this.jdbc = jdbc;
    }

    public List<String> products() {
        return registry.products();
    }

    /** 预览：该设备在 MES 中的原生选货规则码 + 翻译后的 RTD 规则 + 翻译告警。 */
    public RuleTranslation translatedRule(String product, String equipmentId) {
        MesAdapter adapter = adapter(product);
        if (adapter instanceof WaferViewMesAdapter wv) {
            return wv.translateNativeRuleVerbose(equipmentId)
                    .map(t -> new RuleTranslation(product, equipmentId, t.nativeSortRules(), t.rule(), t.warnings()))
                    .orElseThrow(() -> new IllegalArgumentException("设备不存在: " + equipmentId));
        }
        MesEquipment eq = adapter.loadEquipment(equipmentId)
                .orElseThrow(() -> new IllegalArgumentException("设备不存在: " + equipmentId));
        RtdRule rule = adapter.translateNativeRule(equipmentId).orElse(null);
        return new RuleTranslation(product, equipmentId, eq.nativeSortRules(), rule, List.of());
    }

    /**
     * 经 MES 适配器跑一次派工：MES 供候选数据，规则<b>优先用 RTD 配置规则</b>（按工序区），
     * 无则回退到 MES 原生选货规则的翻译；只返回推荐 + 追溯并落库（不回写 MES）。
     */
    public MesDispatchResult dispatch(String product, String equipmentId) {
        MesAdapter adapter = adapter(product);
        MesEquipment eq = adapter.loadEquipment(equipmentId)
                .orElseThrow(() -> new IllegalArgumentException("设备不存在: " + equipmentId));

        // ① 主流程始终优先用 RTD 配置规则（按工序区），无则回退 MES 原生翻译规则
        String ruleSource;
        RtdRule rule = ruleRepo.findEnabledForArea(eq.area()).orElse(null);
        if (rule != null) {
            ruleSource = "RTD配置(" + rule.id() + ")";
        } else {
            rule = adapter.translateNativeRule(equipmentId)
                    .orElseThrow(() -> new IllegalStateException("工序区 " + eq.area() + " 无 RTD 规则，且无可翻译的 MES 原生规则"));
            ruleSource = "MES原生翻译(" + rule.id() + ")";
        }

        List<Map<String, Object>> candidates = adapter.loadCandidates(equipmentId);
        MesStateView state = new MesStateView(candidates, eq);
        DispatchContext ctx = new DispatchContext(
                equipmentId, eq.area(), System.currentTimeMillis(), factors, state);
        Decision d = interpreter.evaluate(rule, ctx, "mes-" + UUID.randomUUID());
        persistTrace(d);

        String recommended = d.recommended().map(c -> c.lotId()).orElse(null);
        return new MesDispatchResult(true, product, equipmentId, eq.nativeSortRules(), ruleSource,
                rule.id(), candidates.size(), d.trace().filtered().size(), recommended, d.trace());
    }

    /** 决策追溯落库（best-effort，失败不影响派工）。 */
    private void persistTrace(Decision d) {
        try {
            String chosen = d.recommended().map(c -> c.lotId()).orElse(null);
            jdbc.update(
                "INSERT INTO decision_trace (decision_id, eq_id, rule_id, ts, steps_json, candidates_json, chosen_lot_id) " +
                "VALUES (?,?,?,?,?,?,?)",
                d.trace().decisionId(), d.equipmentId(), d.ruleId(), new Timestamp(d.trace().ts()),
                mapper.writeValueAsString(d.trace().steps()),
                mapper.writeValueAsString(d.trace().candidates()), chosen);
        } catch (Exception e) {
            log.warn("MES 决策追溯落库失败 decisionId={}: {}", d.trace().decisionId(), e.getMessage());
        }
    }

    private MesAdapter adapter(String product) {
        return registry.get(product)
                .orElseThrow(() -> new IllegalArgumentException("未接入的 MES: " + product + "，可用: " + registry.products()));
    }

    public record RuleTranslation(String product, String equipmentId, List<String> nativeSortRules,
                                  RtdRule rule, List<String> warnings) {}

    public record MesDispatchResult(boolean ok, String product, String equipmentId, List<String> nativeSortRules,
                                    String ruleSource, String ruleId, int candidateCount, int filteredCount,
                                    String recommended, DecisionTrace trace) {}
}
