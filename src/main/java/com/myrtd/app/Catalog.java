package com.myrtd.app;

import com.myrtd.engine.factor.FactorMeta;
import com.myrtd.engine.operator.OperatorMeta;

import java.util.List;

/**
 * 引擎能力目录：对外公布"有哪些算子（及各自参数 schema）、有哪些因子（及含义）"。
 * 这是规则配置 UI 的数据源、规则校验器的核对依据。Jackson 直接序列化为 JSON。
 *
 * @param operators 全部算子元数据
 * @param factors   全部因子元数据
 */
public record Catalog(
        List<OperatorMeta> operators,
        List<FactorMeta> factors
) {}
