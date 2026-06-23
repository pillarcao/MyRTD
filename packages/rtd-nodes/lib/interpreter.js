'use strict';
// 规则解释器 + 决策追溯（移植 RuleInterpreter.java + TraceCollector + DecisionTrace）。
// 候选集在算子间流动，每级记录输入/输出数；硬过滤剔除的候选连同原因进入 filtered。

class RuleInterpreter {
  constructor(operators) { this.operators = operators; }

  /** 执行一条规则，返回 { ruleId, equipmentId, candidates, trace }。算子可同步或异步（async DB 源）。 */
  async evaluate(rule, ctx, decisionId) {
    const steps = [];
    let set = [];
    const filtered = [];

    for (const step of rule.pipeline) {
      const op = this.operators.get(step.op);
      const before = set;
      const beforeCount = set.length;
      const t0 = process.hrtime.bigint();
      set = await op.apply(set, step.config || {}, ctx);
      const elapsedMs = Number(process.hrtime.bigint() - t0) / 1e6;

      if (step.op === 'FILTER') {
        const survived = new Set(set);
        for (const c of before) if (!survived.has(c)) filtered.push(c);
      }
      steps.push({ op: step.op, inputCount: beforeCount, outputCount: set.length, elapsedMs: Number(elapsedMs.toFixed(3)), notes: null });
    }

    const trace = {
      decisionId,
      equipmentId: ctx.equipmentId,
      ruleId: rule.id,
      ts: ctx.now,
      steps,
      candidates: this._candidateTraces(set, ctx),
      filtered: this._candidateTraces(filtered, ctx),
    };

    return { ruleId: rule.id, equipmentId: ctx.equipmentId, candidates: set, trace };
  }

  _candidateTraces(set, ctx) {
    return set.map((c) => {
      const explains = [];
      for (const key of Object.keys(c.factorValues)) {
        if (key.startsWith('_')) { explains.push(`${key}=${c.factor(key)}`); continue; }
        if (ctx.factors.has(key)) explains.push(ctx.factors.explain(key, c, ctx));
      }
      return { lotId: c.lotId, rank: c.rank, tags: [...c.tags], factorExplains: explains };
    });
  }
}

module.exports = { RuleInterpreter };
