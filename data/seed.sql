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
-- 派工规则（pipeline JSON）+ 设备↔规则绑定
-- ============================================================

-- 规则 A：光刻默认（光罩匹配优先 + Q-time 紧急度）→ 绑 SCANNER-03
INSERT INTO rtd_rule (id, name, trigger_type, pipeline_json, version, status, enabled, updated_at) VALUES
  ('litho-default', '光刻默认（罩匹配+Q-time）', 'EQUIPMENT_IDLE',
   '[
      {"op":"GET_LOT_DATA","conn":"main","sql":"SELECT * FROM lot WHERE cur_eqp_id = :eqp AND wip_state IN (''WAITING'',''RUNNABLE'')"},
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
      {"op":"GET_LOT_DATA","conn":"main","sql":"SELECT * FROM lot WHERE cur_eqp_id = :eqp AND wip_state = ''WAITING''"},
      {"op":"DERIVE","factors":["fifo_time"]},
      {"op":"SORT","mode":"keys","keys":[
         {"factor":"fifo_time","dir":"desc","order":1}
      ]},
      {"op":"SELECT","mode":"TOP_N","n":3},
      {"op":"ACTION","type":"RECOMMEND"}
   ]',
   1, 'DEPLOYED', 1, datetime('now'));

-- 模板规则（SiView Template=Yes 演示）：可被复制为新规则的起点
INSERT INTO rtd_rule (id, name, function_code, trigger_type, pipeline_json, version, status, is_template, enabled, updated_at) VALUES
  ('WhatNextTemplate', 'What-Next 标准模板', 'WhatNextLotList', 'EQUIPMENT_IDLE',
   '[
      {"op":"GET_LOT_DATA","conn":"main","sql":"SELECT * FROM lot WHERE cur_eqp_id = :eqp AND wip_state = ''WAITING''"},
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

-- 公告 / BBS 示例（已发布一条）
INSERT INTO notice (title, body, published, created_by, created_at, updated_at) VALUES
  ('系统上线公告', 'MyRTD 实时派工门户已上线。规则改动经「保存」即生效；如有异常请联系 CIM。', 1, 'admin', datetime('now'), datetime('now'));

-- 设备↔规则绑定（派工路由的唯一依据）
INSERT INTO eqp_rule (eqp_id, function_code, rule_id, effective_time, enabled) VALUES
  ('SCANNER-03', 'WHAT_NEXT', 'litho-default', '2026-01-01 00:00:00', 1),
  ('SCANNER-04', 'WHAT_NEXT', 'fifo-simple',   '2026-01-01 00:00:00', 1);
