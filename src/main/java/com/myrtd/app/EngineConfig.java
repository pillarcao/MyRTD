package com.myrtd.app;

import com.myrtd.engine.EngineBootstrap;
import com.myrtd.engine.factor.FactorRegistry;
import com.myrtd.engine.operator.OperatorRegistry;
import com.myrtd.engine.rule.RuleInterpreter;
import com.myrtd.engine.rule.RuleParser;
import com.myrtd.engine.rule.RuleValidator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 把引擎内核（算子/因子注册表、解释器、规则解析器）装配为 Spring Bean。 */
@Configuration
public class EngineConfig {

    @Bean
    public FactorRegistry factorRegistry() {
        return EngineBootstrap.defaultFactors();
    }

    @Bean
    public OperatorRegistry operatorRegistry() {
        return EngineBootstrap.defaultOperators();
    }

    @Bean
    public RuleInterpreter ruleInterpreter(OperatorRegistry operators) {
        return new RuleInterpreter(operators);
    }

    @Bean
    public RuleParser ruleParser() {
        return new RuleParser();
    }

    @Bean
    public RuleValidator ruleValidator(OperatorRegistry operators, FactorRegistry factors) {
        return new RuleValidator(operators, factors);
    }
}
