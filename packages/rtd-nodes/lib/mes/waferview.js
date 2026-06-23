'use strict';
// WaferView (IBM MM Server) MES 适配器。移植 WaferViewMesAdapter.java。
// 复刻 tx13A「次ロット選択要求(LoadRequest)」：候选范围 + 原生选货码翻译。
// POC 直查 wv_* 演示表；真实接入改连 MES 库即可，映射不变。
const translator = require('./rule-translator');

const toMillis = (v) => {
  if (v == null) return v;
  if (typeof v === 'number') return v;
  const t = new Date(String(v).replace(' ', 'T')).getTime();
  return Number.isNaN(t) ? v : t;
};
const num = (o) => { if (typeof o === 'number') return o; const n = Number(String(o).trim()); return Number.isNaN(n) ? 9.0 : n; };
const parseJsonArray = (j) => { if (j == null) return []; if (Array.isArray(j)) return j; try { const v = JSON.parse(String(j)); return Array.isArray(v) ? v : []; } catch { return []; } };

class WaferViewAdapter {
  constructor(db) { this.db = db; }
  get product() { return 'WaferView'; }

  loadEquipment(eqpId) {
    const r = this.db.prepare('SELECT * FROM wv_deqp WHERE eqp_id = ?').get(eqpId);
    if (!r) return null;
    const rules = ['lot_sel_rule1', 'lot_sel_rule2', 'lot_sel_rule3', 'lot_sel_rule4']
      .map((f) => (r[f] == null ? '' : String(r[f]).trim()))
      .filter((c) => c !== '');
    return {
      eqpId: r.eqp_id, area: r.area, state: r.state,
      mountedReticles: parseJsonArray(r.mounted_reticles), qualRecipes: parseJsonArray(r.qual_recipes),
      nativeSortRules: rules, raw: r,
    };
  }

  loadCandidates(eqpId) {
    const eq = this.loadEquipment(eqpId);
    if (!eq) return [];
    const eqpProperty = eq.raw.eqp_property;
    const fabId = eq.raw.fab_id;

    // cur_eqp_id ∈ { 本设备 } ∪ { 所属设备组 } —— 复刻 tx13A VALUES eqp UNION DEQPG_EQP
    const targets = [eqpId];
    for (const g of this.db.prepare('SELECT eqpg_id FROM wv_deqpg_eqp WHERE eqp_id = ?').all(eqpId)) {
      targets.push(g.eqpg_id);
    }
    const ph = targets.map(() => '?').join(',');
    let sql = `SELECT d.lot_id, d.lot_cat, d.prod_id, d.req_cmp_dttm, d.priority, d.hold_flg,
                      s.sublot_id, s.cur_sublot_waf_cnt, s.ope_cmp_dttm, s.ope_progress,
                      s.cur_ope_id, s.recipe, s.required_reticle, s.q_time_remaining,
                      s.q_time_window, s.cr, s.hot_lot
               FROM wv_dsublot s JOIN wv_dlot d ON s.lot_id = d.lot_id
               WHERE s.sublot_stat = 'W' AND s.sublot_categori <> '8'
                 AND s.cur_eqp_id IN (${ph}) `;
    const args = [...targets];
    if (fabId && fabId !== '9999') { sql += 'AND d.fab_id = ? '; args.push(fabId); }
    sql += "AND d.lot_cat NOT IN ('T','C','W') ";
    if (eqpProperty === 'CMP') sql += "AND d.lot_cat <> 'H' ";

    const inhibited = new Set(
      this.db.prepare('SELECT prod_id FROM wv_prod_eqp_ng WHERE eqp_id = ?').all(eqpId).map((r) => r.prod_id),
    );

    return this.db.prepare(sql).all(...args).map((row) => this._toCanonical(row, eq.area, inhibited));
  }

  translateNativeRule(eqpId) {
    const eq = this.loadEquipment(eqpId);
    if (!eq) return null;
    return translator.translate('waferview:' + eqpId, eq.nativeSortRules, []);
  }

  translateNativeRuleVerbose(eqpId) {
    const eq = this.loadEquipment(eqpId);
    if (!eq) return null;
    const warnings = [];
    const rule = translator.translate('waferview:' + eqpId, eq.nativeSortRules, warnings);
    return { nativeSortRules: eq.nativeSortRules, rule, warnings };
  }

  // WaferView 行 → RTD 规范化候选属性词表
  _toCanonical(r, area, inhibited) {
    return {
      lot_id: r.sublot_id,                 // 候选实体为 sublot
      parent_lot_id: r.lot_id,
      area,
      wip_state: 'WAITING',
      recipe: r.recipe,
      required_reticle: r.required_reticle,
      q_time_remaining: r.q_time_remaining,
      q_time_window: r.q_time_window,
      cr: r.cr,
      hot_lot: r.hot_lot,
      ope_progress: r.ope_progress,
      prod_id: r.prod_id,
      lot_cat: r.lot_cat,
      priority: num(r.priority),
      on_hold: /^Y$/i.test(String(r.hold_flg)),
      prod_eqp_inhibited: inhibited.has(r.prod_id),
      fifo_time: toMillis(r.ope_cmp_dttm),
    };
  }
}

module.exports = { WaferViewAdapter };
