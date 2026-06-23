package com.myrtd.app;

import com.myrtd.engine.rule.RuleValidation;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 规则配置中心 REST API（供配置界面消费）。
 * <pre>
 *   GET  /api/rules                列出全部规则
 *   GET  /api/rules/{id}           取单条规则
 *   POST /api/rules/validate       仅校验 pipeline（不落库）   body: { pipelineJson }
 *   POST /api/rules/preview        试跑预览（不落库）          body: { equipmentId, pipelineJson }
 *   POST /api/rules                保存规则（先校验）          body: RuleDto
 *   POST /api/rules/{id}/enabled   启用/停用                  body: { enabled }
 * </pre>
 */
@RestController
@RequestMapping("/api/rules")
public class RuleAdminController {

    private final RuleAdminService service;

    public RuleAdminController(RuleAdminService service) {
        this.service = service;
    }

    @GetMapping
    public List<RuleDto> list() {
        return service.list();
    }

    @GetMapping("/{id}")
    public ResponseEntity<RuleDto> get(@PathVariable String id) {
        return service.get(id).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/validate")
    public RuleValidation validate(@RequestBody ValidateRequest req) {
        return service.validate(req.pipelineJson());
    }

    @PostMapping("/preview")
    public RuleAdminService.PreviewResult preview(@RequestBody PreviewRequest req) {
        return service.preview(req.equipmentId(), req.pipelineJson());
    }

    @PostMapping
    public RuleAdminService.SaveResult save(@RequestBody RuleDto dto) {
        return service.save(dto);
    }

    @PostMapping("/{id}/enabled")
    public ResponseEntity<Void> setEnabled(@PathVariable String id, @RequestBody EnabledRequest req) {
        service.setEnabled(id, req.enabled());
        return ResponseEntity.ok().build();
    }

    public record ValidateRequest(String pipelineJson) {}
    public record PreviewRequest(String equipmentId, String pipelineJson) {}
    public record EnabledRequest(boolean enabled) {}
}
