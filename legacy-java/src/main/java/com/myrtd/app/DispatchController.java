package com.myrtd.app;

import com.myrtd.engine.rule.Decision;
import com.myrtd.engine.trace.DecisionTrace;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 派工 REST API。
 * <pre>
 *   GET /api/dispatch/{equipmentId}   触发一次派工决策，返回排序候选 + 可拔查追溯
 * </pre>
 */
@RestController
@RequestMapping("/api/dispatch")
public class DispatchController {

    private final DispatchService service;

    public DispatchController(DispatchService service) {
        this.service = service;
    }

    @GetMapping("/{equipmentId}")
    public ResponseEntity<DispatchResponse> dispatch(@PathVariable String equipmentId) {
        Decision d = service.dispatch(equipmentId);
        return ResponseEntity.ok(new DispatchResponse(
                d.ruleId(),
                d.equipmentId(),
                d.recommended().map(c -> c.lotId()).orElse(null),
                d.trace()));
    }

    /** 响应 DTO：trace 为 record，Jackson 直接序列化（含每候选的因子解释与名次）。 */
    public record DispatchResponse(
            String ruleId,
            String equipmentId,
            String recommended,
            DecisionTrace trace
    ) {}
}
