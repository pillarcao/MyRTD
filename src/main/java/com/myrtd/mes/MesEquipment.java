package com.myrtd.mes;

import java.util.List;
import java.util.Map;

/**
 * 规范化的设备信息（由各 MES 适配器把本系统的设备模型翻译成此统一形态）。
 *
 * @param eqpId          设备号
 * @param area           工序区（RTD 决策按区收口）
 * @param state          设备状态（IDLE/RUN/DOWN/...）
 * @param mountedReticles 已装载光罩
 * @param qualRecipes    可跑 recipe（qualification）
 * @param nativeSortRules MES 本身的"选货规则码"有序列表（如 WaferView 的 F/P/S/Q…）；
 *                        供适配器翻译为 RTD 的 SORT keys。空列表表示该 MES 无原生选货规则。
 * @param raw            适配器保留的原始字段（调试/扩展用）
 */
public record MesEquipment(
        String eqpId,
        String area,
        String state,
        List<String> mountedReticles,
        List<String> qualRecipes,
        List<String> nativeSortRules,
        Map<String, Object> raw
) {}
