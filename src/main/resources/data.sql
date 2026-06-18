-- ============================================================
-- POC 种子数据：光刻区 (PHOTO) 派工演示场景
-- 对应 rule-model.md §3 的 litho-default 规则示例
-- ============================================================

-- 设备：扫描机 SCANNER-03，空闲，当前装载光罩 MASK-A12
INSERT INTO equipment (eq_id, area, state, mounted_reticles, qual_recipes, updated_at) VALUES
  ('SCANNER-03', 'PHOTO', 'IDLE', '["MASK-A12"]', '["RCP-LITHO-A","RCP-LITHO-B"]', CURRENT_TIMESTAMP);

-- 光罩库
INSERT INTO reticle (reticle_id, status, location, updated_at) VALUES
  ('MASK-A12', 'AVAILABLE', 'SCANNER-03', CURRENT_TIMESTAMP),
  ('MASK-B07', 'AVAILABLE', 'STOCKER-1', CURRENT_TIMESTAMP),
  ('MASK-C01', 'AVAILABLE', 'STOCKER-1', CURRENT_TIMESTAMP);

-- 候选 lot：含匹配/需换罩、不同 Q-time 紧急度、急单
INSERT INTO lot (lot_id, area, step, recipe, required_reticle, wip_state, q_time_remaining, q_time_window, cr, hot_lot, kitted, fifo_time, lot_type, lot_cat, data_quality, updated_at) VALUES
  ('LOT0231', 'PHOTO', 'LITHO-M1', 'RCP-LITHO-A', 'MASK-A12', 'WAITING',  42, 240, 0.85, FALSE, TRUE, TIMESTAMP '2026-06-13 08:10:00', 'PRODUCTION',  'LOGIC',  'OK', CURRENT_TIMESTAMP),
  ('LOT0188', 'PHOTO', 'LITHO-M1', 'RCP-LITHO-A', 'MASK-A12', 'WAITING',  88, 240, 0.91, FALSE, TRUE, TIMESTAMP '2026-06-13 08:05:00', 'PRODUCTION',  'MEMORY', 'OK', CURRENT_TIMESTAMP),
  ('LOT0299', 'PHOTO', 'LITHO-M1', 'RCP-LITHO-A', 'MASK-A12', 'WAITING', 120, 240, 1.10, FALSE, TRUE, TIMESTAMP '2026-06-13 08:20:00', 'ENGINEERING', 'LOGIC',  'OK', CURRENT_TIMESTAMP),
  ('LOT0305', 'PHOTO', 'LITHO-M2', 'RCP-LITHO-B', 'MASK-B07', 'WAITING',  15, 240, 0.60, TRUE,  TRUE, TIMESTAMP '2026-06-13 08:25:00', 'PRODUCTION',  'LOGIC',  'OK', CURRENT_TIMESTAMP),
  ('LOT0210', 'PHOTO', 'LITHO-M2', 'RCP-LITHO-B', 'MASK-C01', 'WAITING', 200, 240, 1.30, FALSE, TRUE, TIMESTAMP '2026-06-13 07:50:00', 'QUAL',        'ANALOG', 'OK', CURRENT_TIMESTAMP);

-- ============================================================
-- WaferView (旧 MES) 演示数据：CMP 区一台设备 + 候选子批
-- 设备选货规则 = Q(Q-time) → P(优先级) → F(FIFO)，演示多键翻译
-- ============================================================
INSERT INTO wv_deqp (eqp_id, area, eqp_property, fab_id, state, mounted_reticles, qual_recipes,
                     lot_sel_rule1, lot_sel_rule2, lot_sel_rule3, lot_sel_rule4) VALUES
  ('WV-CMP-01', 'CMP', 'CMP', '9999', 'IDLE', '["MASK-A12"]', '["RCP-CMP-A","RCP-CMP-B"]', 'Q', 'P', 'F', ' ');

INSERT INTO wv_deqpg_eqp (eqpg_id, eqp_id) VALUES
  ('CMPG-1', 'WV-CMP-01');

INSERT INTO wv_dlot (lot_id, lot_cat, prod_id, req_cmp_dttm, priority, hold_flg, fab_id) VALUES
  ('LOTA0001', 'P', 'PROD-LOGIC', TIMESTAMP '2026-06-19 08:00:00', '3', 'N', '9999'),
  ('LOTA0002', 'P', 'PROD-MEM',   TIMESTAMP '2026-06-19 12:00:00', '5', 'N', '9999'),
  ('LOTA0003', 'P', 'PROD-LOGIC', TIMESTAMP '2026-06-20 08:00:00', '1', 'N', '9999'),
  ('LOTT0009', 'T', 'PROD-TEST',  TIMESTAMP '2026-06-20 08:00:00', '5', 'N', '9999'),
  ('LOTH0004', 'P', 'PROD-LOGIC', TIMESTAMP '2026-06-19 09:00:00', '2', 'Y', '9999'),  -- 被 HOLD
  ('LOTN0005', 'P', 'PROD-NG',    TIMESTAMP '2026-06-19 09:00:00', '2', 'N', '9999'),  -- 产品禁投本设备
  ('LOTQ0006', 'P', 'PROD-LOGIC', TIMESTAMP '2026-06-19 09:00:00', '2', 'N', '9999');  -- recipe 机台未认证

-- 产品×设备禁投：PROD-NG 禁止在 WV-CMP-01 上跑
INSERT INTO wv_prod_eqp_ng (prod_id, eqp_id) VALUES
  ('PROD-NG', 'WV-CMP-01');

-- cur_eqp_id：A0001/A0002 直接指向设备；A0003 指向设备组 CMPG-1（验证 UNION 设备组逻辑）
-- 后三条用于演示"过滤可拔查"：被 HOLD / 禁投 / recipe 不合格
INSERT INTO wv_dsublot (sublot_id, lot_id, sublot_categori, sublot_stat, cur_sublot_waf_cnt,
                        ope_cmp_dttm, ope_progress, cur_eqp_id, cur_ope_id, recipe, required_reticle,
                        q_time_remaining, q_time_window, cr, hot_lot) VALUES
  ('LOTA0001-01', 'LOTA0001', '0', 'W', 25, TIMESTAMP '2026-06-18 07:30:00', 40, 'WV-CMP-01', 'CMP-01', 'RCP-CMP-A', 'MASK-A12',  60, 240, 0.90, FALSE),
  ('LOTA0002-01', 'LOTA0002', '0', 'W', 25, TIMESTAMP '2026-06-18 07:10:00', 55, 'WV-CMP-01', 'CMP-01', 'RCP-CMP-A', 'MASK-A12',  20, 240, 0.70, FALSE),
  ('LOTA0003-01', 'LOTA0003', '0', 'W', 25, TIMESTAMP '2026-06-18 07:50:00', 30, 'CMPG-1',    'CMP-01', 'RCP-CMP-B', 'MASK-B07', 120, 240, 1.20, FALSE),
  ('LOTA0001-99', 'LOTA0001', '8', 'W', 25, TIMESTAMP '2026-06-18 07:30:00', 40, 'WV-CMP-01', 'CMP-01', 'RCP-CMP-A', 'MASK-A12',  60, 240, 0.90, FALSE),
  ('LOTT0009-01', 'LOTT0009', '0', 'W', 25, TIMESTAMP '2026-06-18 06:00:00', 10, 'WV-CMP-01', 'CMP-01', 'RCP-CMP-A', 'MASK-A12', 200, 240, 1.50, FALSE),
  ('LOTH0004-01', 'LOTH0004', '0', 'W', 25, TIMESTAMP '2026-06-18 07:00:00', 50, 'WV-CMP-01', 'CMP-01', 'RCP-CMP-A', 'MASK-A12',  30, 240, 0.80, FALSE),
  ('LOTN0005-01', 'LOTN0005', '0', 'W', 25, TIMESTAMP '2026-06-18 07:05:00', 45, 'WV-CMP-01', 'CMP-01', 'RCP-CMP-A', 'MASK-A12',  35, 240, 0.85, FALSE),
  ('LOTQ0006-01', 'LOTQ0006', '0', 'W', 25, TIMESTAMP '2026-06-18 07:15:00', 35, 'WV-CMP-01', 'CMP-01', 'RCP-CMP-X', 'MASK-A12',  40, 240, 0.88, FALSE);

-- CMP 区 RTD 派工规则（WaferView 接入用；问题①=主流程始终用 RTD 配置规则）
-- 含三道"可拔查"硬过滤（recipe 资格 / HOLD / 禁投）+ Q→P→F 排序（等价旧选货码）
INSERT INTO rtd_rule (id, scope_level, scope_target, trigger_type, pipeline_json, version, enabled, updated_at) VALUES
  ('cmp-default', 'area', 'CMP', 'EQUIPMENT_IDLE',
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
   1, TRUE, CURRENT_TIMESTAMP);

-- 光刻默认派工规则 (pipeline 以 JSON 存储)
INSERT INTO rtd_rule (id, scope_level, scope_target, trigger_type, pipeline_json, version, enabled, updated_at) VALUES
  ('litho-default', 'area', 'PHOTO', 'EQUIPMENT_IDLE',
   '[
      {"op":"LIST","source":"area_wip","wipStates":["WAITING","RUNNABLE"]},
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
   1, TRUE, CURRENT_TIMESTAMP);
