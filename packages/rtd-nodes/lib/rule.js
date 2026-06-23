'use strict';
// 规则解析（移植 RuleParser.java）：pipeline_json → [{op, config}]。
// 每个 pipeline 元素：op 字段为算子类型，其余字段原样进 config。

function parsePipeline(pipelineJson) {
  let raw;
  try {
    raw = typeof pipelineJson === 'string' ? JSON.parse(pipelineJson) : pipelineJson;
  } catch (e) {
    throw new Error('pipeline_json 解析失败: ' + e.message);
  }
  if (!Array.isArray(raw)) throw new Error('pipeline_json 应为数组');
  return raw.map((node) => {
    if (node.op == null) throw new Error('pipeline 步骤缺少 op 字段: ' + JSON.stringify(node));
    const { op, ...config } = node;
    return { op: String(op), config };
  });
}

/** 由 rtd_rule 行构建规则对象（id + pipeline）。 */
function parseRule(row) {
  return {
    id: row.id,
    name: row.name,
    trigger: row.trigger_type,
    status: row.status,
    version: row.version,
    pipeline: parsePipeline(row.pipeline_json),
  };
}

module.exports = { parsePipeline, parseRule };
