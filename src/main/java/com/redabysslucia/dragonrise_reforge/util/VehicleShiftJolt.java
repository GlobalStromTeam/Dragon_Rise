package com.redabysslucia.dragonrise_reforge.util;

import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * 换挡顿挫：挡位一变，接下来 0.15 s 里持续给车"踩一脚刹车"，速度掉几个百分点。
 *
 * <p>为什么做成"逐 tick 乘一个小系数"而不是"一次性砍一刀"：
 * <ul>
 *   <li>一次性砍会在速度曲线上留一个台阶，配合 SBW 的插值看起来像瞬移；</li>
 *   <li>分 3 tick 摊开，视觉上是"顿一下"，物理上也不会把车甩出 OBB。</li>
 * </ul>
 *
 * <p>只在**服务端**执行（挂在 {@link TickEvent.LevelTickEvent} 的 END 阶段）。
 * 不用 mixin 注入 {@code VehicleEntity#tick} 的原因：那个方法是 SBW 从 {@code Entity} 继承/重写的，
 * 在 mod 类上它的运行时名字是 SRG（{@code m_6075_}），refmap 映射不到，dev/prod 必有一端失效。
 *
 * <p>挡位判定用 {@link VehiclePowertrain#gearKey}，它的输入全是同步量，所以客户端算出来的挡位
 * 与服务端完全一致——HUD 与音效的换挡点会和这里的顿挫严格对齐。
 *
 * <p>冷却 {@value #COOLDOWN_TICKS} tick：换挡掉速有可能把车速压回上一挡，
 * 没有冷却就会陷入"换挡 → 掉速 → 降挡 → 再顿"的死循环。
 *
 * <p>升挡 0.40 s 掉 {@value #UPSHIFT_SPEED_LOSS}（明显），降挡 0.30 s 只掉 {@value #DOWNSHIFT_SPEED_LOSS}（轻微）：
 * 滑行时挡位会连续往下跳，如果按升挡的强度掉速，车会像被踩刹车一样立刻停住 —— 这就是之前
 * "撒开 W 溜不动"的真正原因。滑行动量由 {@link VehicleCoast} 单独负责。
 */
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID)
public final class VehicleShiftJolt {

    /** 升挡顿挫持续 tick 数：6 = 0.30 s，8 = 0.40 s，10 = 0.50 s */
    private static final int JOLT_TICKS = 8;
    /** 升挡后的最小间隔（tick）：要比顿挫本身长，否则上一顿还没播完就叠下一顿 */
    private static final int COOLDOWN_TICKS = 16;
    /** 降挡顿挫持续 tick 数：6 = 0.30 s（比升挡短一档，仍落在 0.3~0.5 s 区间） */
    private static final int DOWNSHIFT_JOLT_TICKS = 6;
    /** 降挡后的冷却（tick）：滑行会连续降挡，别让顿挫连着拍 */
    private static final int DOWNSHIFT_GRACE_TICKS = 12;
    /** 低于这个油门视为"松油门滑行"（POWER 的绝对值） */
    private static final float COASTING_POWER_EPSILON = 0.05f;
    /** 升挡：整个顿挫窗口内速度总共掉多少（0.16 = 16%，50 km/h 的车顿一下掉 8 km/h） */
    private static final double UPSHIFT_SPEED_LOSS = 0.16;
    /** 降挡：轻微顿挫（0.05 = 5%），只做"换挡感"，不啃掉滑行动量 */
    private static final double DOWNSHIFT_SPEED_LOSS = 0.05;

    private static final Map<VehicleEntity, State> STATE = new WeakHashMap<>();

    private VehicleShiftJolt() {
    }

    /** 服务端每个世界 tick 扫一遍已加载的载具。 */
    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (!(event.level instanceof ServerLevel level)) {
            return;
        }
        for (Entity entity : level.getAllEntities()) {
            if (entity instanceof VehicleEntity vehicle && !vehicle.isRemoved()) {
                tick(vehicle);
                // 滑行兜底：和顿挫共用一次实体遍历
                VehicleCoast.tick(vehicle);
                // 进阶模式的发动机磨损（普通模式内部直接 return）
                EngineWear.tickOne(vehicle);
            }
        }
    }

    /** 单车推进一 tick。 */
    public static void tick(VehicleEntity vehicle) {
        EngineType type = vehicle.computed().getEngineType();
        if (type != EngineType.TRACK && type != EngineType.WHEEL) {
            return;
        }

        int gearKey = VehiclePowertrain.gearKey(vehicle);
        State state = STATE.computeIfAbsent(vehicle, key -> new State());

        if (state.initialized && gearKey != state.lastGearKey && state.cooldown <= 0) {
            boolean downshift = gearKey < state.lastGearKey;
            state.strength = downshift ? DOWNSHIFT_SPEED_LOSS : UPSHIFT_SPEED_LOSS;
            state.joltLength = downshift ? DOWNSHIFT_JOLT_TICKS : JOLT_TICKS;
            state.jolt = state.joltLength;
            state.cooldown = downshift ? DOWNSHIFT_GRACE_TICKS : COOLDOWN_TICKS;
        }
        state.initialized = true;
        state.lastGearKey = gearKey;

        if (state.cooldown > 0) {
            state.cooldown--;
        }

        if (state.jolt > 0) {
            state.jolt--;
            Vec3 motion = vehicle.getDeltaMovement();
            double factor = Math.pow(1.0 - state.strength, 1.0 / Math.max(1, state.joltLength()));
            vehicle.setDeltaMovement(motion.x * factor, motion.y, motion.z * factor);
            // 让服务端把速度同步给客户端，否则客户端要等下一次位置包才看到减速
            vehicle.hurtMarked = true;
        }
    }

    /** 当前是否处于顿挫窗口（诊断用）。 */
    public static boolean isJolting(VehicleEntity vehicle) {
        State state = STATE.get(vehicle);
        return state != null && state.jolt > 0;
    }

    private static final class State {
        private boolean initialized;
        private int lastGearKey = Integer.MIN_VALUE;
        private int jolt;
        private int joltLength = JOLT_TICKS;
        private double strength = UPSHIFT_SPEED_LOSS;
        private int cooldown;

        int joltLength() {
            return Math.max(1, this.joltLength);
        }
    }
}
