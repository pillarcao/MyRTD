package com.myrtd.mes.waferview;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.myrtd.engine.rule.RtdRule;
import com.myrtd.mes.MesAdapter;
import com.myrtd.mes.MesEquipment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * WaferView (IBM MM Server) MES 适配器。把 tx13A「次ロット選択要求(LoadRequest)」的逻辑接入 RTD：
 * <ul>
 *   <li><b>候选范围</b>：复刻 tx13A 主查询——DSUBLOT 状态'W'、cur_eqp_id 指向本设备/设备组、
 *       排除 sublot_categori='8' 与 lot_cat T/C/W（CMP 另排除 H）。</li>
 *   <li><b>原生选货规则</b>：读 DEQP.LOT_SEL_RULE1..4 → {@link WaferViewRuleTranslator} 翻译为 RtdRule。</li>
 * </ul>
 * 本 POC 直查 H2 中的 wv_* 演示表（取自真实 LS2WDEV DDL 子集）；真实接入改连 MES 库即可，映射不变。
 */
@Component
public class WaferViewMesAdapter implements MesAdapter {

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper = new ObjectMapper();
    private final WaferViewRuleTranslator translator = new WaferViewRuleTranslator();

    public WaferViewMesAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public String product() {
        return "WaferView";
    }

    @Override
    public Optional<MesEquipment> loadEquipment(String equipmentId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM wv_deqp WHERE eqp_id = ?", equipmentId);
        if (rows.isEmpty()) return Optional.empty();
        Map<String, Object> r = lower(rows.get(0));
        List<String> rules = new ArrayList<>();
        for (String f : List.of("lot_sel_rule1", "lot_sel_rule2", "lot_sel_rule3", "lot_sel_rule4")) {
            String code = str(r.get(f));
            if (code != null && !code.isBlank()) rules.add(code.trim());
        }
        return Optional.of(new MesEquipment(
                str(r.get("eqp_id")), str(r.get("area")), str(r.get("state")),
                jsonArray(r.get("mounted_reticles")), jsonArray(r.get("qual_recipes")),
                rules, r));
    }

    @Override
    public List<Map<String, Object>> loadCandidates(String equipmentId) {
        Optional<MesEquipment> eqOpt = loadEquipment(equipmentId);
        if (eqOpt.isEmpty()) return List.of();
        MesEquipment eq = eqOpt.get();
        String eqpProperty = str(eq.raw().get("eqp_property"));
        String fabId = str(eq.raw().get("fab_id"));

        // cur_eqp_id ∈ { 本设备 } ∪ { 本设备所属设备组 }  —— 复刻 tx13A 的 VALUES eqp UNION DEQPG_EQP
        List<Object> targets = new ArrayList<>();
        targets.add(equipmentId);
        for (Map<String, Object> g : jdbc.queryForList(
                "SELECT eqpg_id FROM wv_deqpg_eqp WHERE eqp_id = ?", equipmentId)) {
            targets.add(lower(g).get("eqpg_id"));
        }
        String inPlaceholders = String.join(",", targets.stream().map(t -> "?").toList());

        StringBuilder sql = new StringBuilder(
                "SELECT d.lot_id, d.lot_cat, d.prod_id, d.req_cmp_dttm, d.priority, d.hold_flg, " +
                "       s.sublot_id, s.cur_sublot_waf_cnt, s.ope_cmp_dttm, s.ope_progress, " +
                "       s.cur_ope_id, s.recipe, s.required_reticle, s.q_time_remaining, " +
                "       s.q_time_window, s.cr, s.hot_lot " +
                "FROM wv_dsublot s JOIN wv_dlot d ON s.lot_id = d.lot_id " +
                "WHERE s.sublot_stat = 'W' AND s.sublot_categori <> '8' " +
                "AND s.cur_eqp_id IN (" + inPlaceholders + ") ");
        List<Object> args = new ArrayList<>(targets);
        // 装置 FabId 限定（9999=不限）
        if (fabId != null && !"9999".equals(fabId)) {
            sql.append("AND d.fab_id = ? ");
            args.add(fabId);
        }
        // 一般情况排除测试/控制类批次；CMP 另排除 H（对应 tx13A Z1.18 / Z1.03）
        sql.append("AND d.lot_cat NOT IN ('T','C','W') ");
        if ("CMP".equals(eqpProperty)) {
            sql.append("AND d.lot_cat <> 'H' ");
        }

        // 产品×设备禁投集合（DPROD_EQP_NG）：供 prod_eqp_inhibited 因子判断
        java.util.Set<String> inhibitedProds = new java.util.HashSet<>();
        for (Map<String, Object> r : jdbc.queryForList(
                "SELECT prod_id FROM wv_prod_eqp_ng WHERE eqp_id = ?", equipmentId)) {
            inhibitedProds.add(str(lower(r).get("prod_id")));
        }

        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> row : jdbc.queryForList(sql.toString(), args.toArray())) {
            out.add(toCanonical(lower(row), eq.area(), inhibitedProds));
        }
        return out;
    }

    @Override
    public Optional<RtdRule> translateNativeRule(String equipmentId) {
        return loadEquipment(equipmentId).map(eq ->
                translator.translate("waferview:" + equipmentId, eq.area(), eq.nativeSortRules(), new ArrayList<>()));
    }

    /** 翻译告警一并返回（供 REST 预览展示），不抛异常。 */
    public Optional<TranslatedRule> translateNativeRuleVerbose(String equipmentId) {
        return loadEquipment(equipmentId).map(eq -> {
            List<String> warnings = new ArrayList<>();
            RtdRule rule = translator.translate("waferview:" + equipmentId, eq.area(), eq.nativeSortRules(), warnings);
            return new TranslatedRule(eq.nativeSortRules(), rule, warnings);
        });
    }

    public record TranslatedRule(List<String> nativeSortRules, RtdRule rule, List<String> warnings) {}

    /** WaferView 行 → RTD 规范化候选属性词表（见 MesAdapter javadoc）。 */
    private Map<String, Object> toCanonical(Map<String, Object> r, String area, java.util.Set<String> inhibitedProds) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("lot_id", r.get("sublot_id"));            // 候选实体为 sublot
        m.put("parent_lot_id", r.get("lot_id"));
        m.put("area", area);
        m.put("wip_state", "WAITING");                   // sublot_stat 'W'
        m.put("recipe", r.get("recipe"));
        m.put("required_reticle", r.get("required_reticle"));
        m.put("q_time_remaining", r.get("q_time_remaining"));
        m.put("q_time_window", r.get("q_time_window"));
        m.put("cr", r.get("cr"));
        m.put("hot_lot", r.get("hot_lot"));
        m.put("ope_progress", r.get("ope_progress"));
        m.put("prod_id", r.get("prod_id"));
        m.put("lot_cat", r.get("lot_cat"));
        // priority: CHAR → 数值
        m.put("priority", num(r.get("priority")));
        // 过滤用属性（由可拔查因子 on_hold / prod_eqp_inhibited 判断）
        m.put("on_hold", "Y".equalsIgnoreCase(str(r.get("hold_flg"))));
        m.put("prod_eqp_inhibited", inhibitedProds.contains(str(r.get("prod_id"))));
        // fifo_time: ope_cmp_dttm TIMESTAMP → epoch millis（供 FifoTimeFactor）
        Object ocd = r.get("ope_cmp_dttm");
        if (ocd instanceof Timestamp ts) m.put("fifo_time", ts.getTime());
        return m;
    }

    private List<String> jsonArray(Object json) {
        if (json == null) return List.of();
        try {
            @SuppressWarnings("unchecked")
            List<String> l = mapper.readValue(String.valueOf(json), List.class);
            return l;
        } catch (Exception e) {
            return List.of();
        }
    }

    private static double num(Object o) {
        if (o instanceof Number n) return n.doubleValue();
        try { return Double.parseDouble(String.valueOf(o).trim()); } catch (Exception e) { return 9.0; }
    }

    private static Map<String, Object> lower(Map<String, Object> row) {
        Map<String, Object> m = new LinkedHashMap<>();
        row.forEach((k, v) -> m.put(k.toLowerCase(), v));
        return m;
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }
}
