# WaferView What-Next 规则（多步查询+过滤，对标 tx13A）

> 参考 IBM WaferView `tx13A.sqc`（次ロット選択要求/LoadRequest）的真实选货逻辑，
> 用 MyRTD 的「算子 × 因子 + GET_DATA 数据丰富 + attr 过滤/排序」表达成一条规则。
> 模板文件：[`data/templates/waferview-whatnext.json`](../data/templates/waferview-whatnext.json)（`is_template`，设备无关，用 `:eqp`）。

## 为什么是「多次查询 + 过滤」

真实派工不是一条 SQL：先取 WIP 候选，再**逐项再查**外部数据（设备禁投、逻辑 recipe、qtime、片盒态…）补到候选上，据此**多次过滤**，最后排序选取。
MyRTD 用两个通用能力支撑：

- **`GET_DATA`**：对当前候选**批量再查**一个源，按 key（默认 `lot_id`）把结果列**合并进候选**。占位符：`:lot_ids`（当前候选）/`:eqp`/`:area`。
- **`FILTER` / `SORT` 支持 `attr`**：直接对 GET_DATA 丰富的列过滤/排序（不必先注册因子）。

## 完整管道与 tx13A 映射

| 步骤 | 算子 | 作用 | 数据源 | tx13A 对应 |
|---|---|---|---|---|
| 1 | GET_LOT_DATA | 候选范围 | `DLOT⋈DSUBLOT` | `cur_TX13A_DSUBLOT` 主游标 |
| 2-3 | GET_DATA+FILTER | **EQP inhibit** | `DEQP_STAT.INHIBIT='N'` | tx13A:672 Check equipment inhibit |
| 4 | FILTER | sel_flg='N'（未被选） | `DSUBLOT.SEL_FLG` | tx13A SelFlg≠N→NEXT |
| 5-6 | GET_DATA+FILTER | **逻辑 recipe 存在** + 算 `same_recipe` | `DRECIP_LOOKUP` / `DEQP_STAT.RECIP_ID` | `w1comfunc_005`，查不到→NEXT (Z1.20) |
| 7-8 | GET_DATA+FILTER | **qtime 未超时** | `DQTIME_CONT.TARGET_DTTM` | qtime target_dttm |
| 9 | GET_DATA | 片盒/载具状态 | `DCARRIER.CARSTATS` | DCARRIER |
| 10-11 | DERIVE+SORT | **同 recipe↑ → priority↑ → fifo↓** | — | `RECIPE_SORT_KEY` + `LOT_SEL_RULE` |
| 12-13 | SELECT/ACTION | Top-N 推荐 | — | 选定 sublot |

### 候选范围（步骤 1）
```sql
FROM LWDEV.DSUBLOT s JOIN LWDEV.DLOT d ON s.LOT_ID=d.LOT_ID
WHERE s.SUBLOT_STAT='W' AND s.SUBLOT_CATEGORI<>'8'
  AND s.CUR_EQP_ID IN (VALUES :eqp UNION SELECT EQPG_ID FROM LWDEV.DEQPG_EQP WHERE EQP_ID=:eqp)  -- 设备∪设备组
  AND d.LOT_CAT NOT IN ('T','C','W')                                                              -- 排除测试/控制类
```
（CMP 设备另排除 `lot_cat='H'`，按现场加。）

### 逻辑 recipe + 同 recipe（步骤 5）
```sql
SELECT s.SUBLOT_ID AS lot_id,
       COALESCE(MAX(l.RECIP_ID),'') AS logical_recipe,
       CASE WHEN MAX(l.RECIP_ID)=(SELECT RECIP_ID FROM LWDEV.DEQP_STAT WHERE EQP_ID=:eqp)
            AND MAX(l.RECIP_ID) IS NOT NULL THEN 1 ELSE 0 END AS same_recipe
FROM LWDEV.DSUBLOT s JOIN LWDEV.DLOT d ON s.LOT_ID=d.LOT_ID
LEFT JOIN LWDEV.DRECIP_LOOKUP l
  ON l.ROUTE_ID=s.CUR_ROUTE_ID AND l.ROUTE_VER=s.CUR_ROUTE_VER
 AND l.OPE_NO=s.CUR_OPE_NO AND l.PROD_ID=d.PROD_ID AND l.EQP_ID=:eqp
WHERE s.SUBLOT_ID IN (:lot_ids) GROUP BY s.SUBLOT_ID
```
随后 `FILTER {attr:logical_recipe, op:'!=', value:'', mode:hard}` 剔除无 recipe。

### qtime（步骤 7，DB2 时间差）
```sql
SELECT s.SUBLOT_ID AS lot_id,
  COALESCE(MIN((DAYS(q.TARGET_DTTM)-DAYS(CURRENT TIMESTAMP))*86400
       + (MIDNIGHT_SECONDS(q.TARGET_DTTM)-MIDNIGHT_SECONDS(CURRENT TIMESTAMP))), 999999) AS qtime_remaining_sec
FROM LWDEV.DSUBLOT s LEFT JOIN LWDEV.DQTIME_CONT q ON q.TARGET_SUBLOT_ID=s.SUBLOT_ID
WHERE s.SUBLOT_ID IN (:lot_ids) GROUP BY s.SUBLOT_ID
```
`FILTER {attr:qtime_remaining_sec, op:'>', value:0, mode:hard}`（无 qtime 约束→999999→保留）。

## 怎么用

1. 门户「数据库连接」配 `MMDB`（DB2，含主机/账号）并测试。
2. 「规则管理」找到模板 **WaferViewWhatNext**（Template=Yes）→ **复制**为新规则（如 `wn-<设备>`）。
3. 「设备绑定」把目标设备绑到该规则。
4. 派工看板触发，或 `POST /api/dispatch/<eqpId>`；也可在 Node-RED 可视化编辑这条多步 flow。
5. 现场按实际 schema/表名改 SQL（示例用 `LWDEV`）。

## 提示

- **recipe 用硬过滤**（忠实 tx13A：无 recipe 不派）。若测试库 `DRECIP_LOOKUP` 数据稀疏导致全被剔，可临时把该步 `mode` 改 `soft`（打标 `NO_RECIPE`）观察全流程。
- DB2 CHAR 定长字段右填充空格，引擎已在行标准化统一去尾空格。
- 模板随 `npm run seed` 自动载入；对已有库追加用 `npm run load-templates`。
