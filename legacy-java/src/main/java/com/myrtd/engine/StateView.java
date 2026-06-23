package com.myrtd.engine;

import java.util.List;
import java.util.Map;

/**
 * 决策时对实时状态层（内存快照）的只读视图。
 * 引擎据此取候选与设备/物料状态，不直接查库（保证亚秒级决策）。
 * 具体实现由状态层提供（见 architecture.md §3.3）。
 */
public interface StateView {

    /** 取某工序区在指定 WIP 状态下的候选 lot（LIST 算子默认路径）。返回每个 lot 的原始属性。 */
    List<Map<String, Object>> wipInArea(String area, List<String> wipStates);

    /**
     * 动态取候选（LIST 算子动态 SQL 用）：结构化条件构建 或 原生 SELECT。
     * 实现须保证安全（列/源白名单、SELECT-only、参数化绑定）。
     *
     * @param query 取数描述（结构化或原生，见 {@link StateQuery}）
     * @param area  当前决策工序区，供结构化模式兜底加 area 条件、原生模式绑定 {@code :area}
     */
    List<Map<String, Object>> query(StateQuery query, String area);

    /** 某设备的属性快照（状态、已装载光罩、qual recipe 等）。 */
    Map<String, Object> equipment(String equipmentId);

    /** 某工序区当前 WIP 数（瓶颈/WIP 上限因子用）。 */
    int wipCount(String area);
}
