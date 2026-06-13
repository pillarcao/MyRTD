package com.myrtd.engine;

import com.myrtd.engine.factor.FactorRegistry;

/**
 * 一次派工决策的上下文。
 *
 * @param equipmentId 触发决策的设备
 * @param area        工序区
 * @param now         决策时刻（epoch millis，由触发事件携带，便于回放可重现）
 * @param factors     因子注册表
 * @param state       实时状态只读视图
 */
public record DispatchContext(
        String equipmentId,
        String area,
        long now,
        FactorRegistry factors,
        StateView state
) {}
