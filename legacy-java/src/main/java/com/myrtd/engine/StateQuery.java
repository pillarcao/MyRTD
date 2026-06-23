package com.myrtd.engine;

import java.util.List;

/**
 * LIST 算子的动态取数描述。两种模式（二选一）：
 * <ul>
 *   <li><b>结构化</b>：{@code source} 表/视图 + {@code where} 条件列表 → 后端拼<b>参数化</b> SQL（防注入、列白名单）。业务常用。</li>
 *   <li><b>原生 SQL</b>：{@code sql} 一段 SELECT 文本（支持 {@code :area} 占位符）→ 后端直接执行。工程师高级档。</li>
 * </ul>
 * {@code sql} 非空即走原生模式，{@code source}/{@code where} 被忽略。
 *
 * @param source 结构化模式的数据源（表/视图名；null/空/"area_wip" 视为默认 lot 表）
 * @param where  结构化条件
 * @param sql    原生 SQL（SELECT-only）；非空则优先
 */
public record StateQuery(String source, List<Condition> where, String sql) {

    /** 一个结构化查询条件。{@code op} 取 = != &lt; &lt;= &gt; &gt;= IN LIKE。 */
    public record Condition(String column, String op, Object value) {}

    public boolean isRaw() {
        return sql != null && !sql.isBlank();
    }
}
