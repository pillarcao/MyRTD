'use strict';
// recipe 资格（候选 recipe 须在设备 qual_recipes 内）。移植 RecipeQualifiedFactor.java。
module.exports = {
  key: 'recipe_qualified',
  meta: {
    key: 'recipe_qualified', label: 'recipe资格',
    description: '候选 recipe 是否在设备认证 recipe(qual_recipes)内（WaferView 资格校验）；硬过滤 == true',
    category: '能力', valueType: 'BOOLEAN', higherIsBetter: true,
    usableBy: ['FILTER', 'SORT'],
  },
  compute(c, ctx) {
    const recipe = c.attr('recipe');
    if (recipe == null) return 1;
    const eq = ctx.state.equipment(ctx.equipmentId);
    const qual = eq ? eq.qual_recipes : null;
    return Array.isArray(qual) && qual.includes(recipe) ? 1 : 0;
  },
  explain(c, ctx) {
    const ok = this.compute(c, ctx) === 1;
    return `recipe_qualified=${ok ? '合格' : '不合格(机台未认证此recipe)'} recipe=${c.attr('recipe')}`;
  },
};
