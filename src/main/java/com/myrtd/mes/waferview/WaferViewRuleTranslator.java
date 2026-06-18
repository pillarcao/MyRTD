package com.myrtd.mes.waferview;

import com.myrtd.engine.rule.RtdRule;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 把 WaferView 设备的原生选货规则码（DEQP.LOT_SEL_RULE1..4）翻译成一条 RTD 规则。
 *
 * <p>旧 MES tx13A 的选货 = 按 lot_sel_rule1..4 依次作为排序键（见 tx13A.sqc 的 ORDER BY 分支）。
 * 这与 RTD 的 SORT 多键模型一一对应，故可机械翻译：
 *
 * <pre>
 *   F FIFO          ope_cmp_dttm ASC   → factor fifo_time      dir desc(等待越久越前)
 *   P 优先级         priority ASC       → factor priority       dir asc (值越小越前)
 *   S 进度/滞后      ope_progress DESC  → factor ope_progress   dir desc
 *   Q Q-time        target_dttm DESC   → factor q_time_urgency  dir desc
 *   R 同 recipe      recip 分组         → factor setup_cost      dir asc (换型成本小=同recipe优先)
 *   E 装置间(交期)    req_cmp_dttm ASC   → factor cr             dir asc (CR 小=交期紧)
 *   C CMP / T T2T   专用               → 兜底 fifo_time desc（记 warning，后续可在 RTD 细化）
 * </pre>
 * 末尾固定追加 fifo_time desc 作为兜底键（对应 tx13A 基础 ORDER BY 的 sort_dttm）。
 */
public class WaferViewRuleTranslator {

    /** 一个选货码 → (factor, dir)。 */
    private record Key(String factor, String dir) {}

    private static final Map<Character, Key> MAP = new LinkedHashMap<>();
    static {
        MAP.put('F', new Key("fifo_time", "desc"));
        MAP.put('P', new Key("priority", "asc"));
        MAP.put('S', new Key("ope_progress", "desc"));
        MAP.put('Q', new Key("q_time_urgency", "desc"));
        MAP.put('R', new Key("setup_cost", "asc"));
        MAP.put('E', new Key("cr", "asc"));
        // C(CMP)/T(Tool2Tool) 无直接因子，兜底 FIFO
    }

    /**
     * 翻译。
     *
     * @param ruleId   生成的规则 id
     * @param area     工序区（用于 scope）
     * @param ruleCodes 有序选货码（如 ['Q','P','F']），空白码已剔除
     * @param warnings  收集翻译告警（未映射码等）；可为 null
     */
    public RtdRule translate(String ruleId, String area, List<String> ruleCodes, List<String> warnings) {
        List<Map<String, Object>> sortKeys = new ArrayList<>();
        Set<String> factorsUsed = new LinkedHashSet<>();
        int order = 1;
        for (String code : ruleCodes) {
            if (code == null || code.isBlank()) continue;
            char c = Character.toUpperCase(code.trim().charAt(0));
            Key k = MAP.get(c);
            if (k == null) {
                if (warnings != null) warnings.add("选货码 '" + c + "' 暂无对应因子，已用 FIFO 兜底（可在 RTD 配置界面细化）");
                k = new Key("fifo_time", "desc");
            }
            sortKeys.add(sortKey(k.factor(), k.dir(), order++));
            factorsUsed.add(k.factor());
        }
        // 兜底键：FIFO（对应 tx13A 基础 sort_dttm）
        sortKeys.add(sortKey("fifo_time", "desc", order));
        factorsUsed.add("fifo_time");
        // mask_match 用于追溯展示与软过滤
        factorsUsed.add("mask_match");

        List<RtdRule.PipelineStep> pipeline = new ArrayList<>();
        pipeline.add(new RtdRule.PipelineStep("LIST", mapOf("wipStates", List.of("WAITING"))));
        pipeline.add(new RtdRule.PipelineStep("DERIVE", mapOf("factors", new ArrayList<>(factorsUsed))));
        pipeline.add(new RtdRule.PipelineStep("SORT", mapOf("mode", "keys", "keys", sortKeys)));
        pipeline.add(new RtdRule.PipelineStep("SELECT", mapOf("mode", "TOP_N", "n", 5)));
        pipeline.add(new RtdRule.PipelineStep("ACTION", mapOf("type", "RECOMMEND")));

        return new RtdRule(ruleId,
                new RtdRule.Envelope("EQUIPMENT_IDLE", new RtdRule.Scope("area", area)),
                pipeline);
    }

    private static Map<String, Object> sortKey(String factor, String dir, int order) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("factor", factor); m.put("dir", dir); m.put("order", order);
        return m;
    }

    private static Map<String, Object> mapOf(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }
}
