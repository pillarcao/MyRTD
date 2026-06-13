package com.myrtd.demo;

import com.myrtd.engine.StateView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * POC 用内存状态视图，数据与 resources/data.sql 的光刻场景一致。
 * 生产环境替换为读 H2/PostgreSQL 的 JDBC 实现（schema 见 resources/schema.sql），
 * 引擎与规则无需任何改动——这正是 StateView 抽象的意义。
 */
public class InMemoryStateView implements StateView {

    private final List<Map<String, Object>> lots = new ArrayList<>();
    private final Map<String, Map<String, Object>> equipment = new LinkedHashMap<>();

    public InMemoryStateView() {
        equipment.put("SCANNER-03", eq("SCANNER-03", "PHOTO", "IDLE", List.of("MASK-A12")));

        lots.add(lot("LOT0231", "MASK-A12", 42,  240, 0.85, false));
        lots.add(lot("LOT0188", "MASK-A12", 88,  240, 0.91, false));
        lots.add(lot("LOT0299", "MASK-A12", 120, 240, 1.10, false));
        lots.add(lot("LOT0305", "MASK-B07", 15,  240, 0.60, true));   // 急单, 需换罩, Q-time 紧
        lots.add(lot("LOT0210", "MASK-C01", 200, 240, 1.30, false));  // 需换罩, 不急
    }

    @Override
    public List<Map<String, Object>> wipInArea(String area, List<String> wipStates) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> l : lots) {
            if (area.equals(l.get("area")) && wipStates.contains(l.get("wip_state"))) {
                out.add(l);
            }
        }
        return out;
    }

    @Override
    public Map<String, Object> equipment(String equipmentId) {
        return equipment.get(equipmentId);
    }

    @Override
    public int wipCount(String area) {
        return (int) lots.stream().filter(l -> area.equals(l.get("area"))).count();
    }

    private static Map<String, Object> eq(String id, String area, String state, List<String> mounted) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("eq_id", id);
        m.put("area", area);
        m.put("state", state);
        m.put("mounted_reticles", mounted);
        return m;
    }

    private static Map<String, Object> lot(String id, String reticle, double qRem, double qWin, double cr, boolean hot) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("lot_id", id);
        m.put("area", "PHOTO");
        m.put("wip_state", "WAITING");
        m.put("required_reticle", reticle);
        m.put("q_time_remaining", qRem);
        m.put("q_time_window", qWin);
        m.put("cr", cr);
        m.put("hot_lot", hot);
        return m;
    }
}
