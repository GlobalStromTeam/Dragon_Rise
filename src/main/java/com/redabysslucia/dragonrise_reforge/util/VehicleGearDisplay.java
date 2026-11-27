package com.redabysslucia.dragonrise_reforge.util;

import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * HUD 挡位显示（含空挡过渡）。
 *
 * <p>物理挡位由 {@link VehiclePowertrain#instantGear} 直接给出，但它有两个显示上的毛病：
 * <ol>
 *   <li>换挡顿挫会掉速，掉速又可能把挡位推回上一挡 —— 数字会"1/2/1/2"来回跳；</li>
 *   <li>完全静止时仍显示 1 挡，而车其实是停着的。</li>
 * </ol>
 *
 * <p>这里在**显示层**加一台小状态机：
 * <ul>
 *   <li>目标挡位一变 → 立刻显示 <b>N</b>，持续 {@value #NEUTRAL_TICKS} tick（0.4 s，与升挡顿挫同长）；</li>
 *   <li>N 期间目标挡继续变化只更新"待挂挡位"，不会重新计时，所以数字不会闪；</li>
 *   <li>计时结束挂到最新的目标挡；</li>
 *   <li>车停住（车速 < 1.5 km/h 且没给油）→ 直接显示 N。</li>
 * </ul>
 *
 * <p>只影响显示：音效、音高、转向倍率、换挡顿挫全部仍用 {@link VehiclePowertrain} 的物理挡位。
 */
public final class VehicleGearDisplay {

    /** N 挡停留 tick 数：8 tick = 0.4 s，与升挡顿挫的时长对齐 */
    private static final int NEUTRAL_TICKS = 8;
    /** 静止判定（km/h） */
    private static final double STANDSTILL_KMH = 1.5;
    /** 静止挂 N 的油门上限（踩油门就显示 1 挡，准备起步） */
    private static final float IDLE_THROTTLE = 0.03f;
    /** 空挡哨兵：不会与任何真实挡位 key 冲突 */
    private static final int NEUTRAL = Integer.MIN_VALUE;

    private static final Map<VehicleEntity, State> STATE = new WeakHashMap<>();

    private VehicleGearDisplay() {
    }

    /** 当前应显示在 HUD 上的挡位文字：{@code N} / {@code 1..6} / {@code R1..R2}。 */
    public static String name(VehicleEntity vehicle) {
        EngineType type = vehicle.computed().getEngineType();
        if (type != EngineType.TRACK && type != EngineType.WHEEL) {
            return VehiclePowertrain.specFor(vehicle)
                    .gearName(VehiclePowertrain.instantGear(vehicle), false);
        }

        double kmh = Math.abs(VehiclePowertrain.signedMps(vehicle) * 3.6);
        float throttle = Math.abs(vehicle.getPower());
        int target = VehiclePowertrain.gearKey(vehicle);
        State state = STATE.computeIfAbsent(vehicle, key -> new State());

        // 1) 停住 → 空挡
        if (kmh < STANDSTILL_KMH && throttle < IDLE_THROTTLE) {
            state.display = NEUTRAL;
            state.pending = NEUTRAL;
            state.timer = 0;
            state.lastTarget = target;
            return "N";
        }

        // 2) 目标挡位变化 → 进 N，开始计时（计时期间只更新待挂挡位）
        if (state.initialized && target != state.lastTarget) {
            if (state.timer <= 0) {
                state.timer = NEUTRAL_TICKS;
                state.display = NEUTRAL;
            }
            state.pending = target;
        }
        state.initialized = true;
        state.lastTarget = target;

        // 3) 计时结束挂上最新目标挡
        if (state.timer > 0) {
            if (--state.timer == 0) {
                state.display = state.pending;
            }
        } else if (state.display == NEUTRAL) {
            state.display = target;
        }

        return label(vehicle, state.display);
    }

    /** 把内部 key 转成挡位文字：{@code key >= 0} 前进挡，{@code key < 0} 倒挡（-1 → R1）。 */
    private static String label(VehicleEntity vehicle, int key) {
        if (key == NEUTRAL) {
            return "N";
        }
        if (key < 0) {
            return "R" + (-key);
        }
        return String.valueOf(key + 1);
    }

    private static final class State {
        private boolean initialized;
        private int lastTarget = Integer.MAX_VALUE;
        private int display = NEUTRAL;
        private int pending = NEUTRAL;
        private int timer;
    }
}
