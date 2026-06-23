'use strict';
// 规则生命周期状态机（SiView slide 10/37）：Draft → ReadyForRelease → Released → Deployed。
// 状态存 rtd_rule.status。每次保存编辑回到 DRAFT 并 version+1。

const STATUS = ['DRAFT', 'READY_FOR_RELEASE', 'RELEASED', 'DEPLOYED'];
const LABEL = {
  DRAFT: '草稿', READY_FOR_RELEASE: '待发布', RELEASED: '已发布', DEPLOYED: '已部署',
};

// 允许的状态迁移（动作 → {from, to}）
const TRANSITIONS = {
  ready: { from: ['DRAFT'], to: 'READY_FOR_RELEASE' },           // 编辑完成，提交评审
  withdraw: { from: ['READY_FOR_RELEASE'], to: 'DRAFT' },         // 撤回
  release: { from: ['READY_FOR_RELEASE'], to: 'RELEASED' },       // 评审通过，发布到共享位
  deploy: { from: ['RELEASED', 'DEPLOYED'], to: 'DEPLOYED' },     // 部署到运行时
  revise: { from: ['RELEASED', 'DEPLOYED'], to: 'DRAFT' },        // 重新编辑（产生新草稿）
};

function nowIso() { return new Date().toISOString().replace('T', ' ').slice(0, 19); }

/** 执行一次生命周期动作。返回 {status} 或抛出带中文原因的错误。 */
function transition(db, ruleId, action) {
  const t = TRANSITIONS[action];
  if (!t) throw new Error('未知的生命周期动作: ' + action);
  const row = db.prepare('SELECT status FROM rtd_rule WHERE id = ?').get(ruleId);
  if (!row) throw new Error('规则不存在: ' + ruleId);
  if (!t.from.includes(row.status)) {
    throw new Error(`当前状态「${LABEL[row.status] || row.status}」不能执行「${action}」（需 ${t.from.map((s) => LABEL[s]).join('/')}）`);
  }
  db.prepare('UPDATE rtd_rule SET status = ?, updated_at = ? WHERE id = ?').run(t.to, nowIso(), ruleId);
  return { status: t.to, label: LABEL[t.to] };
}

module.exports = { STATUS, LABEL, TRANSITIONS, transition, nowIso };
