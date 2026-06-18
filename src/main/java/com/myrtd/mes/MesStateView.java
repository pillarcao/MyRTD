package com.myrtd.mes;

import com.myrtd.engine.StateQuery;
import com.myrtd.engine.StateView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 把一次 LoadRequest 的 MES 快照（候选集 + 设备）桥接为引擎的 {@link StateView}，
 * 使现有算子/因子/解释器在<b>任意 MES</b> 之上零改动运行——MES 适配抽象的落点。
 *
 * <p>候选已由适配器按该 MES 的候选范围筛好，这里仅按 WIP 状态做轻量过滤；
 * 原生 SQL 不适用于快照（如需直查 MES 库由具体适配器实现）。
 */
public class MesStateView implements StateView {

    private final List<Map<String, Object>> candidates;
    private final MesEquipment equipment;

    public MesStateView(List<Map<String, Object>> candidates, MesEquipment equipment) {
        this.candidates = candidates == null ? List.of() : candidates;
        this.equipment = equipment;
    }

    @Override
    public List<Map<String, Object>> wipInArea(String area, List<String> wipStates) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> c : candidates) {
            Object st = c.get("wip_state");
            if (wipStates.isEmpty() || st == null || wipStates.contains(String.valueOf(st))) {
                out.add(c);
            }
        }
        return out;
    }

    @Override
    public Map<String, Object> equipment(String equipmentId) {
        if (equipment == null) return null;
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("eq_id", equipment.eqpId());
        m.put("area", equipment.area());
        m.put("state", equipment.state());
        m.put("mounted_reticles", equipment.mountedReticles());
        m.put("qual_recipes", equipment.qualRecipes());
        return m;
    }

    @Override
    public int wipCount(String area) {
        return candidates.size();
    }

    @Override
    public List<Map<String, Object>> query(StateQuery query, String area) {
        if (query.isRaw()) {
            throw new UnsupportedOperationException("MES 快照视图不支持原生 SQL；请用结构化条件或在适配器内直查 MES 库");
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> c : candidates) {
            boolean keep = true;
            for (StateQuery.Condition cond : query.where() == null ? List.<StateQuery.Condition>of() : query.where()) {
                if (!match(c.get(cond.column()), cond.op(), cond.value())) { keep = false; break; }
            }
            if (keep) out.add(c);
        }
        return out;
    }

    private static boolean match(Object actual, String op, Object expected) {
        String o = op == null ? "=" : op.trim().toUpperCase();
        if ("IN".equals(o)) {
            List<?> vals = expected instanceof List<?> l ? l : List.of(expected);
            return vals.stream().anyMatch(v -> String.valueOf(v).equals(String.valueOf(actual)));
        }
        if ("!=".equals(o) || "<>".equals(o)) return !String.valueOf(actual).equals(String.valueOf(expected));
        return String.valueOf(actual).equals(String.valueOf(expected));
    }
}
