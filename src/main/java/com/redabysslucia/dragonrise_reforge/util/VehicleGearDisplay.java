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
 *   <li><b>升挡</b>：确认 {@value #CONFIRM_TICKS} tick 后显示 <b>N</b>，持续 {@value #NEUTRAL_TICKS} tick；</li>
 *   <li><b>降挡</b>：确认后直接切到低挡，<b>不走 N</b>——降挡要的是转速被拉高，不是空挡掉转；</li>
 *   <li>N 期间目标挡继续变化只更新"待挂挡位"，不会重新计时，所以数字不会闪；</li>
 *   <li>计时结束挂到最新的目标挡；</li>
 *   <li>车停住（车速 < 1.5 km/h 且没给油）→ 直接显示 N。</li>
 * </ul>
 *
 * <p>只影响显示：音效、音高、转向倍率、换挡顿挫全部仍用 {@link VehiclePowertrain} 的物理挡位。
 */
public final class VehicleGearDisplay {

    /** N 挡停留 tick 数：12 tick = 0.6 s，必须**长于**升挡顿挫（0.4 s），否则顿挫还没结束就挂上挡了 */
    private static final int NEUTRAL_TICKS = 12;
    /** 目标挡要连续确认几 tick 才认（过滤单 tick 抖动） */
    private static final int CONFIRM_TICKS = 2;
    /** 升挡挂挡后的"压制期"：顿挫掉 16% 车速会把挡位弹回上一挡，压制住它，避免再来一次 N */
    private static final int HOLD_TICKS = 30;
    /** 降挡后的短压制期：降挡顿挫只有 5%，不需要压很久；太长会让 HUD 数字跟不上减速 */
    private static final int DOWNSHIFT_HOLD_TICKS = 8;
    /** 降挡也过一下 N，但只 4 tick（0.2 s）——它是"换挡的一瞬"，不是升挡那种泄压 */
    private static final int DOWNSHIFT_NEUTRAL_TICKS = 4;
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

        // 0) 高级模式手动挂到 N：直接显示 N，不做任何过渡
        if (AdvancedDriving.manualSlot(vehicle) == AdvancedDriving.SLOT_NEUTRAL) {
            state.display = NEUTRAL;
            state.pending = NEUTRAL;
            state.candidateTicks = 0;
            state.timer = 0;
            state.hold = 0;
            return "N";
        }

        // 0.5) 手动模式：始终显示玩家挂着的挡位 —— 车停住但挂着 1 挡，HUD 就显示 1。
        // 只有真的挂到 N 槽位才显示 N；换挡也不插 N 过渡。
        if (AdvancedDriving.manualSlot(vehicle) != AdvancedDriving.SLOT_NONE) {
            state.display = target;
            state.pending = target;
            state.candidateTicks = 0;
            state.timer = 0;
            state.hold = 0;
            return label(vehicle, target);
        }

        // 1) 停住 → 空挡（只对自动挡：自动挡没有"挂着挡"的概念，停住就是空挡）
        if (kmh < STANDSTILL_KMH && throttle < IDLE_THROTTLE) {
            state.display = NEUTRAL;
            state.pending = NEUTRAL;
            state.candidateTicks = 0;
            state.timer = 0;
            state.hold = 0;
            return "N";
        }

        // 2) 目标挡变化 → 连续确认 CONFIRM_TICKS 才认，然后进 N
        // 自动挡走这条路：换挡时 HUD 过一下 N、转速掉到怠速再爬（配合 VehicleRpm 的 idleDip）
        if (target != state.display && state.display != NEUTRAL) {
            if (target == state.candidate) {
                state.candidateTicks++;
            } else {
                state.candidate = target;
                state.candidateTicks = 1;
            }

            boolean downshift = target < state.display;
            // 降挡请求在压制期内直接丢掉：换挡顿挫会掉 16% 车速，很容易把挡位弹回上一挡，
            // 不压制就会变成"升挡 → N → 掉速回上一挡 → N → 再升挡 → N"，来回跳好几次 N。
            boolean downshiftBlocked = downshift && state.hold > 0;
            boolean confirmed = state.timer <= 0 && state.candidateTicks >= CONFIRM_TICKS;

            if (!downshiftBlocked && confirmed) {
                // 两个方向都要过 N，但含义不同：
                //   升挡 N = 泄压：转速掉到怠速再爬（0.6 s）
                //   降挡 N = 换挡的一瞬：只 0.2 s，转速照常被拉高（isUpshiftNeutral 为 false）
                state.display = NEUTRAL;
                state.pending = target;
                state.upshiftNeutral = !downshift;
                state.timer = downshift ? DOWNSHIFT_NEUTRAL_TICKS : NEUTRAL_TICKS;
                state.candidateTicks = 0;
            }
        } else {
            state.candidateTicks = 0;
        }

        // 3) N 期间一直跟随最新目标；计时结束挂上它，并进入压制期
        if (state.timer > 0) {
            state.pending = target;
            if (--state.timer == 0) {
                state.display = state.pending;
                state.hold = state.upshiftNeutral ? HOLD_TICKS : DOWNSHIFT_HOLD_TICKS;
            }
        } else if (state.display == NEUTRAL) {
            state.display = target;
        }

        if (state.hold > 0) {
            state.hold--;
        }

        return label(vehicle, state.display);
    }

    /**
     * 当前这个 N 是不是"升挡泄压"的 N。
     * {@code true}  → 音效可以把转速掉到怠速（升挡）
     * {@code false} → 只是显示 N，转速照常按物理挡位算（降挡，要拉高）
     */
    public static boolean isUpshiftNeutral(VehicleEntity vehicle) {
        State state = STATE.get(vehicle);
        return state != null && state.display == NEUTRAL && state.upshiftNeutral;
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
        private int display = NEUTRAL;
        private int pending = NEUTRAL;
        private int candidate = NEUTRAL;
        private int candidateTicks;
        private int timer;
        /** 挂挡后的压制期：期间忽略降挡 */
        private int hold;
        /** 当前 N 是否是升挡泄压（true = 可以掉到怠速） */
        private boolean upshiftNeutral;
    }
}
