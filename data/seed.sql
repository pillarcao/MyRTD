-- ============================================================
-- POC 种子数据 (SQLite)。由原 data.sql 移植 + 按设备路由改造。
-- 演示要点：SCANNER-03 与 SCANNER-04 同属 PHOTO 区，却绑定【不同】规则，
--           证明派工路由只认设备 ID（eqp_rule），与 area 无关。
-- ============================================================

-- ---------- 设备 ----------
INSERT INTO equipment (eq_id, area, state, mounted_reticles, qual_recipes, updated_at) VALUES
  ('SCANNER-03', 'PHOTO', 'IDLE', '["MASK-A12"]', '["RCP-LITHO-A","RCP-LITHO-B"]', datetime('now')),
  ('SCANNER-04', 'PHOTO', 'IDLE', '["MASK-B07"]', '["RCP-LITHO-A","RCP-LITHO-B"]', datetime('now'));

-- ---------- 光罩 ----------
INSERT INTO reticle (reticle_id, status, location, updated_at) VALUES
  ('MASK-A12', 'AVAILABLE', 'SCANNER-03', datetime('now')),
  ('MASK-B07', 'AVAILABLE', 'SCANNER-04', datetime('now')),
  ('MASK-C01', 'AVAILABLE', 'STOCKER-1', datetime('now'));

-- ---------- 候选 lot（cur_eqp_id 指向具体设备）----------
-- SCANNER-03 的候选（沿用原 litho 场景）
INSERT INTO lot (lot_id, area, cur_eqp_id, step, recipe, required_reticle, wip_state, q_time_remaining, q_time_window, cr, hot_lot, kitted, fifo_time, lot_type, lot_cat, data_quality, updated_at) VALUES
  ('LOT0231', 'PHOTO', 'SCANNER-03', 'LITHO-M1', 'RCP-LITHO-A', 'MASK-A12', 'WAITING',  42, 240, 0.85, 0, 1, '2026-06-13 08:10:00', 'PRODUCTION',  'LOGIC',  'OK', datetime('now')),
  ('LOT0188', 'PHOTO', 'SCANNER-03', 'LITHO-M1', 'RCP-LITHO-A', 'MASK-A12', 'WAITING',  88, 240, 0.91, 0, 1, '2026-06-13 08:05:00', 'PRODUCTION',  'MEMORY', 'OK', datetime('now')),
  ('LOT0299', 'PHOTO', 'SCANNER-03', 'LITHO-M1', 'RCP-LITHO-A', 'MASK-A12', 'WAITING', 120, 240, 1.10, 0, 1, '2026-06-13 08:20:00', 'ENGINEERING', 'LOGIC',  'OK', datetime('now')),
  ('LOT0305', 'PHOTO', 'SCANNER-03', 'LITHO-M2', 'RCP-LITHO-B', 'MASK-B07', 'WAITING',  15, 240, 0.60, 1, 1, '2026-06-13 08:25:00', 'PRODUCTION',  'LOGIC',  'OK', datetime('now')),
  ('LOT0210', 'PHOTO', 'SCANNER-03', 'LITHO-M2', 'RCP-LITHO-B', 'MASK-C01', 'WAITING', 200, 240, 1.30, 0, 1, '2026-06-13 07:50:00', 'QUAL',        'ANALOG', 'OK', datetime('now'));

-- SCANNER-04 的候选（用于演示另一条规则）
INSERT INTO lot (lot_id, area, cur_eqp_id, step, recipe, required_reticle, wip_state, q_time_remaining, q_time_window, cr, hot_lot, kitted, fifo_time, lot_type, lot_cat, data_quality, updated_at) VALUES
  ('LOT0400', 'PHOTO', 'SCANNER-04', 'LITHO-M3', 'RCP-LITHO-A', 'MASK-B07', 'WAITING', 180, 240, 1.05, 0, 1, '2026-06-13 09:00:00', 'PRODUCTION', 'LOGIC',  'OK', datetime('now')),
  ('LOT0401', 'PHOTO', 'SCANNER-04', 'LITHO-M3', 'RCP-LITHO-A', 'MASK-B07', 'WAITING', 160, 240, 0.95, 0, 1, '2026-06-13 08:40:00', 'PRODUCTION', 'MEMORY', 'OK', datetime('now')),
  ('LOT0402', 'PHOTO', 'SCANNER-04', 'LITHO-M3', 'RCP-LITHO-A', 'MASK-B07', 'WAITING', 210, 240, 1.20, 0, 1, '2026-06-13 09:10:00', 'PRODUCTION', 'LOGIC',  'OK', datetime('now'));

-- ============================================================
-- WaferView (旧 MES) 演示数据：CMP 区一台设备 + 候选子批
-- 选货规则 = Q(Q-time) → P(优先级) → F(FIFO)
-- ============================================================
INSERT INTO wv_deqp (eqp_id, area, eqp_property, fab_id, state, mounted_reticles, qual_recipes,
                     lot_sel_rule1, lot_sel_rule2, lot_sel_rule3, lot_sel_rule4) VALUES
  ('WV-CMP-01', 'CMP', 'CMP', '9999', 'IDLE', '["MASK-A12"]', '["RCP-CMP-A","RCP-CMP-B"]', 'Q', 'P', 'F', ' ');

INSERT INTO wv_deqpg_eqp (eqpg_id, eqp_id) VALUES
  ('CMPG-1', 'WV-CMP-01');

INSERT INTO wv_dlot (lot_id, lot_cat, prod_id, req_cmp_dttm, priority, hold_flg, fab_id) VALUES
  ('LOTA0001', 'P', 'PROD-LOGIC', '2026-06-19 08:00:00', '3', 'N', '9999'),
  ('LOTA0002', 'P', 'PROD-MEM',   '2026-06-19 12:00:00', '5', 'N', '9999'),
  ('LOTA0003', 'P', 'PROD-LOGIC', '2026-06-20 08:00:00', '1', 'N', '9999'),
  ('LOTT0009', 'T', 'PROD-TEST',  '2026-06-20 08:00:00', '5', 'N', '9999'),
  ('LOTH0004', 'P', 'PROD-LOGIC', '2026-06-19 09:00:00', '2', 'Y', '9999'),
  ('LOTN0005', 'P', 'PROD-NG',    '2026-06-19 09:00:00', '2', 'N', '9999'),
  ('LOTQ0006', 'P', 'PROD-LOGIC', '2026-06-19 09:00:00', '2', 'N', '9999');

INSERT INTO wv_prod_eqp_ng (prod_id, eqp_id) VALUES
  ('PROD-NG', 'WV-CMP-01');

INSERT INTO wv_dsublot (sublot_id, lot_id, sublot_categori, sublot_stat, cur_sublot_waf_cnt,
                        ope_cmp_dttm, ope_progress, cur_eqp_id, cur_ope_id, recipe, required_reticle,
                        q_time_remaining, q_time_window, cr, hot_lot) VALUES
  ('LOTA0001-01', 'LOTA0001', '0', 'W', 25, '2026-06-18 07:30:00', 40, 'WV-CMP-01', 'CMP-01', 'RCP-CMP-A', 'MASK-A12',  60, 240, 0.90, 0),
  ('LOTA0002-01', 'LOTA0002', '0', 'W', 25, '2026-06-18 07:10:00', 55, 'WV-CMP-01', 'CMP-01', 'RCP-CMP-A', 'MASK-A12',  20, 240, 0.70, 0),
  ('LOTA0003-01', 'LOTA0003', '0', 'W', 25, '2026-06-18 07:50:00', 30, 'CMPG-1',    'CMP-01', 'RCP-CMP-B', 'MASK-B07', 120, 240, 1.20, 0),
  ('LOTA0001-99', 'LOTA0001', '8', 'W', 25, '2026-06-18 07:30:00', 40, 'WV-CMP-01', 'CMP-01', 'RCP-CMP-A', 'MASK-A12',  60, 240, 0.90, 0),
  ('LOTT0009-01', 'LOTT0009', '0', 'W', 25, '2026-06-18 06:00:00', 10, 'WV-CMP-01', 'CMP-01', 'RCP-CMP-A', 'MASK-A12', 200, 240, 1.50, 0),
  ('LOTH0004-01', 'LOTH0004', '0', 'W', 25, '2026-06-18 07:00:00', 50, 'WV-CMP-01', 'CMP-01', 'RCP-CMP-A', 'MASK-A12',  30, 240, 0.80, 0),
  ('LOTN0005-01', 'LOTN0005', '0', 'W', 25, '2026-06-18 07:05:00', 45, 'WV-CMP-01', 'CMP-01', 'RCP-CMP-A', 'MASK-A12',  35, 240, 0.85, 0),
  ('LOTQ0006-01', 'LOTQ0006', '0', 'W', 25, '2026-06-18 07:15:00', 35, 'WV-CMP-01', 'CMP-01', 'RCP-CMP-X', 'MASK-A12',  40, 240, 0.88, 0);

-- ============================================================
-- 派工规则（pipeline JSON）+ 设备↔规则绑定
-- ============================================================

-- 规则 A：光刻默认（光罩匹配优先 + Q-time 紧急度）→ 绑 SCANNER-03
INSERT INTO rtd_rule (id, name, trigger_type, pipeline_json, version, status, enabled, updated_at) VALUES
  ('litho-default', '光刻默认（罩匹配+Q-time）', 'EQUIPMENT_IDLE',
   '[
      {"op":"LIST","wipStates":["WAITING","RUNNABLE"]},
      {"op":"DERIVE","factors":["q_time_urgency","mask_match"]},
      {"op":"FILTER","rules":[
         {"factor":"mask_match","mode":"soft","tag":"UNMATCHED"}
      ]},
      {"op":"GROUP","by":"none"},
      {"op":"SORT","mode":"keys","keys":[
         {"factor":"mask_match","dir":"desc","order":1},
         {"factor":"q_time_urgency","dir":"desc","order":2}
      ]},
      {"op":"SELECT","mode":"TOP_N","n":5},
      {"op":"ACTION","type":"RECOMMEND"}
   ]',
   1, 'DEPLOYED', 1, datetime('now'));

-- 规则 B：纯 FIFO（先到先服务）→ 绑 SCANNER-04（同区不同规则，证明按设备路由）
INSERT INTO rtd_rule (id, name, trigger_type, pipeline_json, version, status, enabled, updated_at) VALUES
  ('fifo-simple', '纯 FIFO 先到先服务', 'EQUIPMENT_IDLE',
   '[
      {"op":"LIST","wipStates":["WAITING"]},
      {"op":"DERIVE","factors":["fifo_time"]},
      {"op":"SORT","mode":"keys","keys":[
         {"factor":"fifo_time","dir":"desc","order":1}
      ]},
      {"op":"SELECT","mode":"TOP_N","n":3},
      {"op":"ACTION","type":"RECOMMEND"}
   ]',
   1, 'DEPLOYED', 1, datetime('now'));

-- 规则 C：CMP（含三道可拔查硬过滤 + Q→P→F）→ 绑 WV-CMP-01（MES 路径用）
INSERT INTO rtd_rule (id, name, trigger_type, pipeline_json, version, status, enabled, updated_at) VALUES
  ('cmp-default', 'CMP 默认（资格/HOLD/禁投 + Q→P→F）', 'EQUIPMENT_IDLE',
   '[
      {"op":"LIST","wipStates":["WAITING"]},
      {"op":"DERIVE","factors":["recipe_qualified","on_hold","prod_eqp_inhibited","q_time_urgency","priority","fifo_time","mask_match"]},
      {"op":"FILTER","rules":[
         {"factor":"recipe_qualified","mode":"hard","op":"==","value":true},
         {"factor":"on_hold","mode":"hard","op":"==","value":false},
         {"factor":"prod_eqp_inhibited","mode":"hard","op":"==","value":false}
      ]},
      {"op":"SORT","mode":"keys","keys":[
         {"factor":"q_time_urgency","dir":"desc","order":1},
         {"factor":"priority","dir":"asc","order":2},
         {"factor":"fifo_time","dir":"desc","order":3}
      ]},
      {"op":"SELECT","mode":"TOP_N","n":5},
      {"op":"ACTION","type":"RECOMMEND"}
   ]',
   1, 'DEPLOYED', 1, datetime('now'));

-- 模板规则（SiView Template=Yes 演示）：可被复制为新规则的起点
INSERT INTO rtd_rule (id, name, function_code, trigger_type, pipeline_json, version, status, is_template, enabled, updated_at) VALUES
  ('WhatNextTemplate', 'What-Next 标准模板', 'WhatNextLotList', 'EQUIPMENT_IDLE',
   '[
      {"op":"LIST","wipStates":["WAITING"]},
      {"op":"DERIVE","factors":["q_time_urgency","priority","fifo_time","mask_match"]},
      {"op":"FILTER","rules":[{"factor":"mask_match","mode":"soft","tag":"UNMATCHED"}]},
      {"op":"SORT","mode":"keys","keys":[
         {"factor":"q_time_urgency","dir":"desc","order":1},
         {"factor":"priority","dir":"asc","order":2},
         {"factor":"fifo_time","dir":"desc","order":3}
      ]},
      {"op":"SELECT","mode":"TOP_N","n":5},
      {"op":"ACTION","type":"RECOMMEND"}
   ]',
   1, 'RELEASED', 1, 1, datetime('now'));

-- 设备↔规则绑定（派工路由的唯一依据）
INSERT INTO eqp_rule (eqp_id, function_code, rule_id, effective_time, enabled) VALUES
  ('SCANNER-03', 'WHAT_NEXT', 'litho-default', '2026-01-01 00:00:00', 1),
  ('SCANNER-04', 'WHAT_NEXT', 'fifo-simple',   '2026-01-01 00:00:00', 1),
  ('WV-CMP-01',  'WHAT_NEXT', 'cmp-default',   '2026-01-01 00:00:00', 1);
