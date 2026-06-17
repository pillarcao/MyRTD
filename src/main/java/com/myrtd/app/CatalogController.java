package com.myrtd.app;

import com.myrtd.engine.factor.Factor;
import com.myrtd.engine.factor.FactorRegistry;
import com.myrtd.engine.operator.Operator;
import com.myrtd.engine.operator.OperatorRegistry;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Comparator;
import java.util.List;

/**
 * 能力目录 REST API。
 * <pre>
 *   GET /api/catalog   返回全部算子（含参数 schema）与因子（含元数据），供配置 UI 与校验器消费
 * </pre>
 */
@RestController
@RequestMapping("/api/catalog")
public class CatalogController {

    private final OperatorRegistry operators;
    private final FactorRegistry factors;

    public CatalogController(OperatorRegistry operators, FactorRegistry factors) {
        this.operators = operators;
        this.factors = factors;
    }

    @GetMapping
    public ResponseEntity<Catalog> catalog() {
        return ResponseEntity.ok(new Catalog(
                operators.all().stream()
                        .map(Operator::describe)
                        .sorted(Comparator.comparing(m -> m.op()))
                        .toList(),
                factors.all().stream()
                        .map(Factor::describe)
                        .sorted(Comparator.comparing(m -> m.key()))
                        .toList()));
    }
}
