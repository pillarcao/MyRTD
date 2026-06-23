package com.myrtd.engine.factor;

/**
 * 因子分类（docs/rule-model.md §2）。供配置 UI 分组展示因子目录。
 */
public enum FactorCategory {
    交期("交期类"),
    时效("时效类"),
    能力("能力类"),
    资源("资源类"),
    换型("换型类"),
    产能("产能类"),
    优先级("优先级"),
    公平("公平性");

    private final String label;

    FactorCategory(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
