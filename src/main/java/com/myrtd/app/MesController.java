package com.myrtd.app;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * MES 接入 REST API。
 * <pre>
 *   GET /api/mes/products                          已接入的 MES 产品列表
 *   GET /api/mes/{product}/equipment/{eqpId}/rule  预览该设备原生选货规则 → 翻译后的 RTD 规则
 *   GET /api/mes/{product}/dispatch/{eqpId}        经该 MES 适配器跑一次派工（原生逻辑在 RTD 引擎中执行）
 * </pre>
 */
@RestController
@RequestMapping("/api/mes")
public class MesController {

    private final MesDispatchService service;

    public MesController(MesDispatchService service) {
        this.service = service;
    }

    @GetMapping("/products")
    public List<String> products() {
        return service.products();
    }

    @GetMapping("/{product}/equipment/{equipmentId}/rule")
    public MesDispatchService.RuleTranslation rule(@PathVariable String product,
                                                   @PathVariable String equipmentId) {
        return service.translatedRule(product, equipmentId);
    }

    @GetMapping("/{product}/dispatch/{equipmentId}")
    public MesDispatchService.MesDispatchResult dispatch(@PathVariable String product,
                                                         @PathVariable String equipmentId) {
        return service.dispatch(product, equipmentId);
    }
}
