package com.myrtd.engine.operator;

import com.myrtd.engine.Candidate;
import com.myrtd.engine.DispatchContext;

import java.util.List;
import java.util.Map;

/**
 * 算子：对候选集做一次变换（rule-model.md §1）。
 * 管道按顺序依次执行算子，候选集在算子间流动。
 *
 * <p>算子是稳定内核（List/Derive/Filter/Group/Sort/Select/Action），数量少、几乎不增长。
 */
public interface Operator {

    /** 算子类型标识，如 "FILTER"、"SORT"。与规则 pipeline 中的 op 字段对应。 */
    String op();

    /**
     * 执行算子。
     *
     * @param in     上游候选（LIST 算子忽略，自行取源）
     * @param config 该算子在规则中的配置（来自 pipeline step）
     * @param ctx    决策上下文
     * @return 变换后的候选集
     */
    List<Candidate> apply(List<Candidate> in, Map<String, Object> config, DispatchContext ctx);

    /**
     * 自描述元数据，公布本算子接受的参数规格，供配置 UI 动态生成表单、供校验器核对。
     * 默认仅给出 op 标识与空参数表，各算子覆盖填充真实参数 schema。
     */
    default OperatorMeta describe() {
        return new OperatorMeta(op(), op(), op(), List.of());
    }
}
