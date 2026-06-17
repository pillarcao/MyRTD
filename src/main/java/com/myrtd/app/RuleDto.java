package com.myrtd.app;

/**
 * 规则传输对象（管理界面 ⇄ 后端）。pipeline 以 JSON 字符串传输，
 * 与 rtd_rule 表 pipeline_json 列一致，便于前端直接编辑/回显。
 *
 * @param id           规则 id
 * @param scopeLevel   global | area | eq_group | eq
 * @param scopeTarget  作用目标（如工序区 PHOTO）
 * @param trigger      EQUIPMENT_IDLE | LOT_ARRIVAL | TIMER | MANUAL
 * @param pipelineJson 算子链 JSON 字符串
 * @param version      版本号（保存后回填）
 * @param enabled      是否启用
 */
public record RuleDto(
        String id,
        String scopeLevel,
        String scopeTarget,
        String trigger,
        String pipelineJson,
        Integer version,
        Boolean enabled
) {}
