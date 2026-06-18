package com.myrtd.mes;

import com.myrtd.engine.rule.RtdRule;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * MES 接入抽象层（SPI）。RTD 通过本接口对接<b>任意</b> MES 产品（WaferView / Promis / Camstar / 自研 …），
 * 把各家异构的库表/语义翻译成 RTD 的<b>规范化模型</b>，引擎与因子无需为某个 MES 改动。
 *
 * <p>新增一个 MES 接入 = 实现本接口一个类（见 {@code waferview.WaferViewMesAdapter} 范例），
 * 把该 MES 的"设备/候选/原生选货规则"映射到下面三个方法即可。
 *
 * <h3>规范化候选属性词表（loadCandidates 每行须用这些 key，因子据此取值）</h3>
 * <pre>
 *   lot_id*           候选标识（lot 或 sublot 号）
 *   area              工序区
 *   recipe            recipe
 *   required_reticle  所需光罩      （mask_match / setup_cost 用）
 *   wip_state         WAITING/RUNNABLE/...
 *   q_time_remaining  Q-time 剩余(min) / q_time_window 窗口(min)   （q_time_urgency 用）
 *   cr                critical ratio                               （cr 用，旧码 E/交期）
 *   hot_lot           急单(bool/1-0)                               （hot_lot 用）
 *   fifo_time         进站时间 epoch millis                         （fifo_time 用，旧码 F）
 *   priority          优先级数值(越小越优先)                        （priority 用，旧码 P）
 *   ope_progress      工序进度(越大越靠近完工)                       （ope_progress 用，旧码 S）
 *   lot_type/lot_cat  批次用途/类别                                 （lot_type/lot_cat 用）
 * </pre>
 * 适配器只需提供它有的字段；缺失字段对应因子按各自默认处理。
 */
public interface MesAdapter {

    /** MES 产品标识，如 "WaferView"、"Generic"。唯一，用于注册与选择。 */
    String product();

    /** 取规范化设备信息（含该 MES 的原生选货规则码，供翻译）。设备不存在返回 empty。 */
    Optional<MesEquipment> loadEquipment(String equipmentId);

    /**
     * 取该设备 LoadRequest 时的候选集（已按该 MES 的"候选范围"逻辑筛出，并映射为规范化属性词表）。
     * 例：WaferView = 状态'W'、cur_eqp_id 指向本设备/设备组、排除特定类别的 sublot。
     */
    List<Map<String, Object>> loadCandidates(String equipmentId);

    /**
     * 把该设备在 MES 中的<b>原生选货规则</b>翻译成一条 RTD 规则（LIST→FILTER→SORT→SELECT→ACTION）。
     * 让旧 MES 的派工逻辑"零重配"地先在 RTD 里跑起来，之后可在 RTD 配置界面继续增强。
     * 该 MES 无原生规则时返回 empty（此时用 RTD 自身配置的规则）。
     */
    Optional<RtdRule> translateNativeRule(String equipmentId);
}
