package com.myrtd.app;

import com.myrtd.engine.DispatchContext;
import com.myrtd.engine.factor.FactorRegistry;
import com.myrtd.engine.rule.Decision;
import com.myrtd.engine.rule.RtdRule;
import com.myrtd.engine.rule.RuleInterpreter;
import com.myrtd.engine.rule.RuleParser;
import com.myrtd.engine.rule.RuleValidation;
import com.myrtd.engine.rule.RuleValidator;
import com.myrtd.engine.trace.DecisionTrace;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * 规则配置中心服务：列表/读取/校验/试跑预览/保存。
 * 让业务在配置界面"配 → 校验 → 试跑看效果 → 保存即生效（热加载）"形成闭环。
 *
 * <p>复用引擎内核：{@link RuleParser} 解析、{@link RuleValidator} 校验、
 * {@link RuleInterpreter} 执行（预览不落库，正式派工见 {@link DispatchService}）。
 */
@Service
public class RuleAdminService {

    private final JdbcRuleRepository repo;
    private final RuleParser parser;
    private final RuleValidator validator;
    private final RuleInterpreter interpreter;
    private final FactorRegistry factors;
    private final JdbcStateView stateView;

    public RuleAdminService(JdbcRuleRepository repo, RuleParser parser, RuleValidator validator,
                            RuleInterpreter interpreter, FactorRegistry factors, JdbcStateView stateView) {
        this.repo = repo;
        this.parser = parser;
        this.validator = validator;
        this.interpreter = interpreter;
        this.factors = factors;
        this.stateView = stateView;
    }

    public List<RuleDto> list() {
        List<RuleDto> out = new ArrayList<>();
        for (Map<String, Object> r : repo.findAllRows()) out.add(toDto(r));
        return out;
    }

    public Optional<RuleDto> get(String id) {
        return repo.findRowById(id).map(this::toDto);
    }

    /** 仅校验 pipeline JSON（不落库）。解析失败也作为一条错误返回，而非抛异常。 */
    public RuleValidation validate(String pipelineJson) {
        List<RtdRule.PipelineStep> steps;
        try {
            steps = parser.parsePipeline(pipelineJson);
        } catch (RuntimeException e) {
            return RuleValidation.of(List.of("JSON 解析失败: " + e.getMessage()), List.of());
        }
        return validator.validate(steps);
    }

    /**
     * 试跑预览：用给定 pipeline 对某设备跑一次决策，返回决策追溯，但<b>不</b>落库、<b>不</b>改任何规则。
     * 校验不通过则直接返回错误（不执行）。
     */
    public PreviewResult preview(String equipmentId, String pipelineJson) {
        RuleValidation v = validate(pipelineJson);
        if (!v.valid()) {
            return new PreviewResult(false, v, null, null);
        }
        Map<String, Object> eq = stateView.equipment(equipmentId);
        if (eq == null) {
            return new PreviewResult(false,
                    RuleValidation.of(List.of("设备不存在: " + equipmentId), List.of()), null, null);
        }
        String area = String.valueOf(eq.get("area"));
        RtdRule rule = new RtdRule("__preview__",
                new RtdRule.Envelope("MANUAL", new RtdRule.Scope("eq", equipmentId)),
                parser.parsePipeline(pipelineJson));
        DispatchContext ctx = new DispatchContext(
                equipmentId, area, System.currentTimeMillis(), factors, stateView);
        try {
            Decision d = interpreter.evaluate(rule, ctx, "preview-" + UUID.randomUUID());
            String recommended = d.recommended().map(c -> c.lotId()).orElse(null);
            return new PreviewResult(true, v, recommended, d.trace());
        } catch (RuntimeException e) {
            // 执行期错误（如原生 SQL 非法/越权）转为可读错误，避免 500
            return new PreviewResult(false,
                    RuleValidation.of(List.of("执行失败: " + e.getMessage()), v.warnings()), null, null);
        }
    }

    /** 保存（先校验，错误则拒绝保存）。返回保存结果（含新版本号或错误）。 */
    public SaveResult save(RuleDto dto) {
        RuleValidation v = validate(dto.pipelineJson());
        if (!v.valid()) {
            return new SaveResult(false, v, null, null);
        }
        String id = (dto.id() == null || dto.id().isBlank())
                ? "rule-" + UUID.randomUUID().toString().substring(0, 8) : dto.id();
        boolean enabled = dto.enabled() == null || dto.enabled();
        int version = repo.save(id, dto.scopeLevel(), dto.scopeTarget(),
                dto.trigger(), dto.pipelineJson(), enabled);
        return new SaveResult(true, v, id, version);
    }

    public void setEnabled(String id, boolean enabled) {
        repo.setEnabled(id, enabled);
    }

    private RuleDto toDto(Map<String, Object> r) {
        return new RuleDto(
                str(r.get("id")), str(r.get("scope_level")), str(r.get("scope_target")),
                str(r.get("trigger_type")), str(r.get("pipeline_json")),
                r.get("version") == null ? null : ((Number) r.get("version")).intValue(),
                r.get("enabled") == null ? null : toBool(r.get("enabled")));
    }

    private static boolean toBool(Object o) {
        return o instanceof Boolean b ? b : "true".equalsIgnoreCase(String.valueOf(o));
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    /** 试跑预览结果（只暴露可序列化的追溯与推荐 lot，不含内部 Candidate 对象）。 */
    public record PreviewResult(boolean ok, RuleValidation validation,
                                String recommended, DecisionTrace trace) {}

    /** 保存结果。 */
    public record SaveResult(boolean ok, RuleValidation validation, String id, Integer version) {}
}
