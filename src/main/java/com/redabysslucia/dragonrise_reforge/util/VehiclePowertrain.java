package com.redabysslucia.dragonrise_reforge.util;

import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineInfo;
import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.client.audio.VehicleAudioSpec;
import com.redabysslucia.dragonrise_reforge.client.audio.VehicleAudioSpecLoader;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;

/**
 * 载具「虚拟动力总成」的纯计算层：转速、挡位、转向速度倍率、换挡顿挫参数。
 *
 * <p>**必须保持零客户端依赖**：这个类会被物理 mixin 在**专用服务器**上调用，
 * 一旦它（或它引用的类）碰到 {@code net.minecraft.client.*}，服务端就会
 * {@code NoClassDefFoundError}。所以它只依赖 SBW 的数据类、原版实体/向量，
 * 以及纯数据的 {@link VehicleAudioSpec}。
 *
 * <p>全部输入都是两端同步的量（{@code POWER}、{@code DeltaMovement}、{@code EngineInfo}、
 * {@code YRot}），所以服务端与客户端算出来的值完全一致，不会两侧预测打架。
 */
public final class VehiclePowertrain {

    /** 判定倒车的速度阈值（m/s） */
    private static final double REVERSE_THRESHOLD_MPS = 0.4;

    private VehiclePowertrain() {
    }

    /**
     * 该车生效的 {@link VehicleAudioSpec}，优先级：
     * <ol>
     *   <li>载具 JSON 的 {@code EngineAudio} 块（可只写 {@code sound}，其余沿用传动类型默认）；</li>
     *   <li>传动类型默认值（Track / Wheel）。</li>
     * </ol>
     *
     * <p>燃气轮机、特殊车型一律走第 1 条：在载具 JSON 里写
     * {@code "EngineAudio": { "sound": "dragonrise_reforge:gas_turbine_engine" }} 即可，
     * 代码里不维护任何车型名单。
     */
    public static VehicleAudioSpec specFor(VehicleEntity vehicle) {
        VehicleAudioSpec custom = VehicleAudioSpecLoader.find(EntityType.getKey(vehicle.getType()));
        if (custom != null) {
            return custom;
        }
        boolean tracked = vehicle.computed().getEngineType() == EngineType.TRACK;
        return tracked ? VehicleAudioSpec.TRACK : VehicleAudioSpec.WHEEL;
    }

    /**
     * 载具数据里的 {@code EngineInfo.Increment}：油门每 tick 的增量，越大加速越"猛"。
     * 转速的上升速度按它缩放（以默认值 0.02 为 1.0 倍）。
     */
    public static float increment(VehicleEntity vehicle) {
        EngineInfo info = vehicle.getEngineInfo();
        float inc = info == null ? DEFAULT_INCREMENT : info.getIncrement();
        return inc > 0f ? inc : DEFAULT_INCREMENT;
    }

    /** SBW 的 {@code EngineInfo.Increment} 默认值 */
    public static final float DEFAULT_INCREMENT = 0.02f;

    /** 低于怠速的这个比例就算熄火（普通 0.45、进阶 0.65） */
    public static final float STALL_RATIO = 0.45f;
    /** 进阶模式的熄火线：怠速的 65%，比普通模式高一截，动辄就灭 */
    public static final float STALL_RATIO_HARDCORE = 0.65f;

    /** 当前模式下的熄火线比例。 */
    public static float stallRatio() {
        return AdvancedDriving.isHardcore() ? STALL_RATIO_HARDCORE : STALL_RATIO;
    }

    /** 载具数据里的 {@code EngineInfo.MaxForwardSpeedRate}（格/tick）——整条曲线的速度基准。 */
    public static float maxForwardSpeedRate(VehicleEntity vehicle) {
        EngineInfo info = vehicle.getEngineInfo();
        return info instanceof EngineInfo.Wheel wheel ? wheel.getMaxForwardSpeedRate() : 0f;
    }

    /** 顶速（km/h）。 */
    public static double topKmh(VehicleEntity vehicle) {
        return VehicleAudioSpec.topKmh(maxForwardSpeedRate(vehicle));
    }

    /** 带符号车速（米/秒）：速度投影到车体朝向的水平方向，倒车为负。 */
    public static double signedMps(VehicleEntity vehicle) {
        Vec3 motion = vehicle.getDeltaMovement();
        Vec3 look = vehicle.getLookAngle();
        double len = Math.sqrt(look.x * look.x + look.z * look.z);
        if (len < 1.0e-4) {
            return motion.horizontalDistance() * 20.0;
        }
        return (motion.x * look.x + motion.z * look.z) / len * 20.0;
    }

    /**
     * 是否在倒车：行进中看速度方向，静止时看油门意图（这样原地挂 R 也能被识别）。
     * 用「1.5 km/h」作静止阈值，与音效层的判定保持一致。
     */
    public static boolean isReverse(VehicleEntity vehicle) {
        // 高级模式：挂到 R 槽位就是倒挡，挂前进挡/N 就不是
        int slot = AdvancedDriving.manualSlot(vehicle);
        if (slot == AdvancedDriving.SLOT_REVERSE) {
            return true;
        }
        if (slot >= 0 || slot == AdvancedDriving.SLOT_NEUTRAL) {
            return false;
        }

        double kmh = signedMps(vehicle) * 3.6;
        if (Math.abs(kmh) >= 1.5) {
            return kmh < 0;
        }
        return vehicle.getPower() < -0.01f;
    }

    /**
     * 当前坡度：垂直速度 / 水平速度（0.25 = 25% 的坡，下坡为负）。
     * 水平速度太小时返回 0，避免静止在斜坡上读出巨大值。
     */
    public static double slope(VehicleEntity vehicle) {
        Vec3 motion = vehicle.getDeltaMovement();
        double horiz = Math.sqrt(motion.x * motion.x + motion.z * motion.z);
        if (horiz < 0.02) {
            return 0.0;
        }
        return motion.y / horiz;
    }

    /**
     * 当前挡位序号（0 起）。上坡按坡度往下压最多 {@link VehicleAudioSpec#CLIMB_MAX_DOWN_SHIFT} 挡，
     * 同一车速下挡位低 → {@link #instantRpm} 算出来的转速就高，形成"爬坡降挡拉高转"。
     */
    public static int instantGear(VehicleEntity vehicle) {
        // 高级模式：手动槽位优先。N(-1) 与 R(-2) 都按 0 挡算，转速另由 instantRpm 处理
        int slot = AdvancedDriving.manualSlot(vehicle);
        if (slot >= 0) {
            return slot;
        }
        if (slot == AdvancedDriving.SLOT_NEUTRAL || slot == AdvancedDriving.SLOT_REVERSE) {
            return 0;
        }

        // 自动挡：按挡位表里每挡的 top_speed 找挡（数据驱动，边界由开发者写）
        double mps = signedMps(vehicle);
        float absKmh = (float) Math.abs(mps * 3.6);
        boolean reverse = isReverse(vehicle);

        int gear = reverse ? 0 : gearForSpeed(vehicle, absKmh);
        if (!reverse) {
            int drop = VehicleAudioSpec.climbDownShift(slope(vehicle));
            gear = Math.max(0, gear - drop);
        }
        return gear;
    }

    /** 用挡位表的 {@code top_speed} 找挡：第一个能容下车速的挡。 */
    public static int gearForSpeed(VehicleEntity vehicle, float absKmh) {
        var table = VehicleGearTable.of(vehicle);
        for (int i = 0; i < table.length; i++) {
            if (absKmh <= table[i].topSpeed()) {
                return i;
            }
        }
        return table.length - 1;
    }

    /**
     * 换挡检测用的挡位编码：前进挡返回 {@code gear}（0 起），倒挡返回 {@code -1 - gear}，
     * 这样 "R1 → 1 挡" 与 "1 挡 → 2 挡" 都能被识别成换挡。
     */
    public static int gearKey(VehicleEntity vehicle) {
        int gear = instantGear(vehicle);
        return isReverse(vehicle) ? (-1 - gear) : gear;
    }

    /** 由当前状态直接算出的转速（不等插值），已包含爬坡降挡带来的高转。 */
    public static float instantRpm(VehicleEntity vehicle) {
        VehicleAudioSpec spec = specFor(vehicle);

        // 空挡：只有油门在拉转速（怠速 + 油门偏置），车速不参与
        if (AdvancedDriving.manualSlot(vehicle) == AdvancedDriving.SLOT_NEUTRAL) {
            // 空挡轰油：怠速 → 红线，全行程
            float idle = spec.idleRpm();
            float hardMax = VehicleGearTable.hardMaxRpm(vehicle);
            return Math.min(hardMax, idle + Math.abs(vehicle.getPower()) * (hardMax - idle));
        }

        double mps = signedMps(vehicle);
        float absKmh = (float) Math.abs(mps * 3.6);
        float throttle = Math.abs(vehicle.getPower());

        // 静止 + 没给油：发动机空载怠速。挂再高的挡也不会被拖死，
        // 只有踩下油门、负载真正压上来才会拖挡熄火。
        if (absKmh < 1.5f && throttle < 0.05f) {
            return spec.idleRpm();
        }

        int gear = instantGear(vehicle);
        var table = VehicleGearTable.of(vehicle);
        var entry = VehicleGearTable.at(table, gear);
        int gears = Math.max(1, table.length);
        float gearNorm = gears <= 1 ? 0f : (float) Math.max(0, gear) / (gears - 1);
        float idle = spec.idleRpm();

        // 该挡的"每 km/h 多少转"由数据决定：rpm = 车速 × (max_rpm / top_speed)
        float ratioRpm = absKmh * entry.rpmPerKmh();

        // 怠速托底按挡位平方衰减：1 挡 1000 转完全托住（起步靠离合滑摩），
        // 2 挡 640、3 挡 360、4 挡 160、5/6 挡几乎为 0 —— 高挡低速直接被拽到怠速以下
        // 进阶模式用三次方，托底掉得更快 —— 同样挂 3 挡，普通模式还算能走，进阶模式已经拖死
        float lugFactor = AdvancedDriving.isHardcore()
                ? (1f - gearNorm) * (1f - gearNorm) * (1f - gearNorm)
                : (1f - gearNorm) * (1f - gearNorm);
        float floor = idle * lugFactor;

        // 油门只能小幅帮忙（滑摩），高挡救不回来
        float throttleHelp = throttle * spec.throttleRpmBoost() * lugFactor * 0.5f;

        // 上限是**整体红线**，不是该挡的最佳换挡转速 —— 惯性/手动挂低挡可以冲过 shift_rpm
        return Math.min(VehicleGearTable.hardMaxRpm(vehicle), Math.max(ratioRpm, floor) + throttleHelp);
    }

    /**
     * 挡位限速系数：第 i 挡的最高车速 = 顶速 × (i+1)/前进挡数。
     * 与 {@code gearFor} 的分段完全一致，所以自动挡下它不会限制任何东西（车速本来就落在那一段里），
     * 但手动挂低挡时会把车速按死在该挡上限。
     */
    public static float gearSpeedFactor(VehicleEntity vehicle) {
        VehicleAudioSpec spec = specFor(vehicle);
        int gears = Math.max(1, spec.forwardGears());

        // 空挡：踩油门也不推车（0 系数 → 速度目标 0）
        if (AdvancedDriving.manualSlot(vehicle) == AdvancedDriving.SLOT_NEUTRAL) {
            return 0f;
        }
        if (isReverse(vehicle)) {
            return (1.2f) / gears;
        }
        int gear = Math.max(0, Math.min(gears - 1, instantGear(vehicle)));
        var table = VehicleGearTable.of(vehicle);
        float gearTop = VehicleGearTable.at(table, gear).topSpeed();
        float wholeTop = Math.max(1f, (float) topKmh(vehicle));

        // 余量按挡位递减：低挡给得多（起步有力），高挡给得少（避免在挡顶抖）
        float gearNorm = table.length <= 1 ? 0f : (float) gear / (table.length - 1);
        float headroom = 1.35f - (1.35f - 1.10f) * gearNorm;

        return Math.max(0.05f, Math.min(1f, gearTop / wholeTop * headroom));
    }

    /** 当前挡位内的车速进度（0 = 刚到落点，1 = 到该挡顶）。 */
    public static double gearProgress(VehicleEntity vehicle) {
        double kmh = Math.abs(signedMps(vehicle) * 3.6);
        int gear = Math.max(0, instantGear(vehicle));

        var table = VehicleGearTable.of(vehicle);
        double top = VehicleGearTable.at(table, gear).topSpeed();
        double bottom = gear <= 0 ? 0.0 : VehicleGearTable.at(table, gear - 1).topSpeed();
        double p = (kmh - bottom) / Math.max(1.0e-3, top - bottom);
        return Math.max(0.0, Math.min(1.0, p));
    }

    /**
     * 扭矩系数 —— **挂错挡的惩罚就靠它**。
     *
     * <pre>
     *   torque = 0.15 + 0.85 × 挡内车速进度 + (1 - 挡位归一化) × 0.50
     * </pre>
     *
     * 三项分别代表：
     * <ul>
     *   <li><b>基础负载</b> 0.15：挂上挡就有最低推力；</li>
     *   <li><b>车速进度</b>：车速没起来就是"拖挡"，越接近挡顶越有劲；</li>
     *   <li><b>低挡补偿</b>：1 挡 +0.50 保证起步有力，6 挡 +0 挂高挡起步必肉。</li>
     * </ul>
     * 所以从 1 挡直接跳到 5 挡时，车速远在该挡落点之下 → 进度 ≈ 0 → 扭矩只剩 0.25 左右，
     * 车几乎推不动，必须降回匹配的挡位才有劲。
     */
    public static float torqueFactor(VehicleEntity vehicle) {
        VehicleAudioSpec spec = specFor(vehicle);
        int gears = Math.max(1, spec.forwardGears());
        int gear = Math.max(0, Math.min(gears - 1, instantGear(vehicle)));
        float gearNorm = gears <= 1 ? 0f : (float) gear / (gears - 1);

        // 用「当前挡下的实际转速」衡量负载，而不是车速进度：
        // 进度模型有个致命死锁 —— 在挡位分界前一点升挡，新挡的进度算出来是 0，
        // 扭矩掉到最低，目标车速低于当前车速，车就永远卡在那个速度上不去。
        // 转速模型没有这个问题：只要转速没低到怠速，扭矩就还在，车会慢慢爬出这个挡。
        float rpmNorm = (instantRpm(vehicle) - spec.idleRpm())
                / Math.max(1f, spec.maxRpm() - spec.idleRpm());
        rpmNorm = Math.max(0f, Math.min(1f, rpmNorm));

        // 低挡补偿用三次方：1 挡 +0.55，2 挡 +0.28，3 挡 +0.14……6 挡 +0
        double lowGearBonus = Math.pow(1.0 - gearNorm, 3.0) * 0.80;

        float value = (float) (0.10 + 0.90 * Math.sqrt(rpmNorm) + lowGearBonus);

        // 该挡的扭矩系数（JSON gears[].torque）：只在**低转**放大，红线处回到 1 倍。
        // 这样 torque 大 = 起步/中段更有劲，但不会把稳态速度也顶上去（顶速仍由 speedFactor 决定）。
        var table = VehicleGearTable.of(vehicle);
        float torque = VehicleGearTable.at(table, gear).torque();
        float torqueBonus = 1f + (torque - 1f) * (1f - rpmNorm);
        value *= Math.max(0.10f, torqueBonus);

        return Math.max(0.05f, Math.min(3f, value));
    }

    /**
     * 是否熄火：手动挡、挂着前进挡、转速被拖到熄火线以下。
     *
     * <p>纯函数（只看同步量），两端算出来一致 —— 客户端用它静音，服务端用它切掉推力，
     * 否则会出现"引擎已经死了、车还在自己往前爬"。
     */
    public static boolean isStalled(VehicleEntity vehicle) {
        int slot = AdvancedDriving.manualSlot(vehicle);
        if (slot < 0) {
            return false;   // 自动挡由 controller 选挡，不会进熄火区间
        }
        VehicleAudioSpec spec = specFor(vehicle);

        // 扭矩大的挡位拖得动更低的转速：熄火线按该挡 torque 下调
        var table = VehicleGearTable.of(vehicle);
        float torque = VehicleGearTable.at(table, instantGear(vehicle)).torque();
        float line = spec.idleRpm() * stallRatio() / Math.max(0.5f, torque);

        return instantRpm(vehicle) < line;
    }

    /** 动力总成对 SBW「最大前进速率」的总缩放：挡位限速 × 扭矩系数。 */
    public static float drivetrainFactor(VehicleEntity vehicle) {
        EngineType type = vehicle.computed().getEngineType();
        if (type != EngineType.TRACK && type != EngineType.WHEEL) {
            return 1f;
        }
        if (isStalled(vehicle)) {
            return 0f;   // 熄火：一点推力都不给，车只能滑行甚至停住
        }
        return gearSpeedFactor(vehicle) * torqueFactor(vehicle);
    }

    /* ---------------- 高速转向限制（进阶模式） ---------------- */

    /** SBW wheelEngine 的舵角上限：{@code clamp(..., -0.8, 0.8) * 0.75} */
    private static final float STEER_MAX_ANGLE = 0.6f;
    /** 开始衰减的参考车速（格/tick）：1.0 ≈ 72 km/h */
    private static final double STEER_SPEED_REF = 1.0;
    /** 低速舵角系数（1.5 = 比原版更灵活一点） */
    private static final float STEER_ANGLE_LOW = 1.5f;
    /** 高速舵角系数（0.2 = 只剩两成，高速一把打不死方向） */
    private static final float STEER_ANGLE_HIGH = 0.2f;

    /** 当前车速下允许的最大舵角（rad）。 */
    public static float steerMaxAngle(VehicleEntity vehicle) {
        double hs = vehicle.getDeltaMovement().horizontalDistance();
        float n = (float) Math.max(0.0, Math.min(1.0, hs / STEER_SPEED_REF));
        return STEER_MAX_ANGLE * (STEER_ANGLE_LOW + (STEER_ANGLE_HIGH - STEER_ANGLE_LOW) * n);
    }

    /**
     * 高速转向限制：把已经写进 {@code rudderRot} 的舵角按车速夹小，并把被削掉的偏航补回去。
     *
     * <p>SBW {@code wheelEngine} 的偏航公式：
     * <pre>
     *   rudderRot = clamp(rudderRot - deltaRot, -0.8, 0.8) * 0.75
     *   yRot -= max((涉水 6 : 12) × 车速, 0) × rudderRot × (power > 0 ? 1 : -1)
     * </pre>
     * 舵角从 {@code raw} 夹到 {@code clamped} 后车头会多转 {@code K × 车速 × (clamped - raw) × sign}，
     * 这里反向补掉，保证只限制舵角、不改变行进方向。
     *
     * @return 是否做了夹取
     */
    public static boolean applyHighSpeedSteerLimit(VehicleEntity vehicle) {
        if (!AdvancedDriving.isHighSpeedSteerLimit()) {
            return false;
        }
        if (vehicle.computed().getEngineType() != EngineType.WHEEL) {
            return false;
        }

        float raw = vehicle.getRudderRot();
        float max = steerMaxAngle(vehicle);
        float clamped = Math.max(-max, Math.min(max, raw));
        if (Math.abs(clamped - raw) < 1.0e-4f) {
            return false;
        }

        double hs = vehicle.getDeltaMovement().horizontalDistance();
        double k = (vehicle.isInWater() && !vehicle.onGround() ? 6.0 : 12.0) * hs;
        double sign = vehicle.getPower() > 0f ? 1.0 : -1.0;

        vehicle.setYRot((float) (vehicle.getYRot() + k * (clamped - raw) * sign));
        vehicle.setRudderRot(clamped);
        return true;
    }

    /** 转速决定的转向速度倍率（怠速 ~ 红线）；非地面载具恒为 1。 */
    public static float steerSpeedFactor(VehicleEntity vehicle) {
        EngineType type = vehicle.computed().getEngineType();
        if (type != EngineType.TRACK && type != EngineType.WHEEL) {
            return 1f;
        }
        return specFor(vehicle).steerSpeedFactor(instantRpm(vehicle));
    }
}
