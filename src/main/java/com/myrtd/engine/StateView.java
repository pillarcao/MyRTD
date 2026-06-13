package com.myrtd.engine;

import java.util.List;
import java.util.Map;

/**
 * 决策时对实时状态层（内存快照）的只读视图。
 * 引擎据此取候选与设备/物料状态，不直接查库（保证亚秒级决策）。
 * 具体实现由状态层提供（见 architecture.md §3.3）。
 */
public interface StateView {

    /** 取某工序区在指定 WIP 状态下的候选 lot（LIST 算子用）。返回每个 lot 的原始属性。 */
    List<Map<String, Object>> wipInArea(String area, List<String> wipStates);

    /** 某设备的属性快照（状态、已装载光罩、qual recipe 等）。 */
    Map<String, Object> equipment(String equipmentId);

    /** 某工序区当前 WIP 数（瓶颈/WIP 上限因子用）。 */
    int wipCount(String area);
}
