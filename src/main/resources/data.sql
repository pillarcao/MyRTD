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
