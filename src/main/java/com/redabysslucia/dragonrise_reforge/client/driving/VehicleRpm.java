package com.redabysslucia.dragonrise_reforge.client.driving;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.powertrain.AdvancedDriving;
import com.redabysslucia.dragonrise_reforge.powertrain.DrivingState;
import com.redabysslucia.dragonrise_reforge.powertrain.PowertrainSpec;
import com.redabysslucia.dragonrise_reforge.powertrain.Steering;
import com.redabysslucia.dragonrise_reforge.powertrain.Transmission;
import com.redabysslucia.dragonrise_reforge.powertrain.VehicleGearTable;
import com.redabysslucia.dragonrise_reforge.powertrain.VehiclePowertrain;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/** 供 HUD 和音效共用的客户端读数。每个逻辑 tick 采样一次，渲染和播放只读。 */
public final class VehicleRpm {
    /** 参与推进的最大距离（格），更远听不到也就不必算 */
    private static final double MAX_TRACK_DISTANCE_SQR = 96.0 * 96.0;
    /**
     * 转速上升插值：1 挡 0.50 → 最高挡 0.10（差 5 倍）。
     * 挡位越高传动比越小，同车速增量带来的转速增量本来就更少，
     * 这里再把插值速度一起压下去，形成"越往上越闷"的手感。
     */
    private static final float RPM_LERP_UP_LOW = 0.50f;
    private static final float RPM_LERP_UP_HIGH = 0.10f;
    /** 以上系数还要乘「载具 Increment / 默认 Increment」的缩放，并夹在这个区间里 */
    private static final float RPM_LERP_UP_MIN = 0.05f;
    private static final float RPM_LERP_UP_MAX = 0.85f;
    /** 转速回落的插值系数（每 tick）：松油门掉得慢，像真车有惯性 */
    private static final float RPM_LERP_DOWN = 0.10f;
    /** 换挡瞬间的插值系数：让音高干脆地砸到落点再爬（0.35 太黏，2~3 tick 内到位） */
    private static final float RPM_LERP_SHIFT = 0.45f;
    /** 进空挡（换挡过渡 / 静止）时掉到怠速的插值系数：0.4 s 内要掉到怠速附近，得快 */
    private static final float RPM_LERP_NEUTRAL = 0.35f;
    /** 出空挡后爬回目标转速的插值系数（比常规快，别让加速听起来拖泥带水） */
    private static final float RPM_LERP_RECOVER = 0.25f;
    /** 出空挡后保持"快速爬升"的 tick 数 */
    private static final int RECOVER_TICKS = 8;
    private static final int SHIFT_DIP_TICKS = 10;
    private static final float IDLE_STEER_DROOP = 0.08f;
    /** 空挡转速地板的开关：false 时 N 挡沿用物理挡位转速（只剩 HUD 显示 N） */
    private static final boolean NEUTRAL_IDLE_DIP = true;
    /** 满舵判定：车体每 tick 偏航多少度算"打满方向"（坦克原地转约 1~2°/tick，取 1.2 让中等转向就近满舵） */
    private static final float STEER_FULL_DEG_PER_TICK = 1.2f;
    /** 转向强度的平滑系数（每 tick） */
    private static final float STEER_SMOOTH = 0.18f;

    private static final Map<VehicleEntity, VehicleRpm> LIVE = new IdentityHashMap<>();

    private final VehicleGearDisplay display = new VehicleGearDisplay();
    private PowertrainSpec spec;
    private double topKmh;
    private float shiftRpm;
    private float rpm;
    private float rpmO;
    private float power;
    private final PivotRpm pivot = new PivotRpm();
    private float lastYaw = Float.NaN;
    private float steer;
    private int gear;
    private int gearKey;
    private int recoverTicks;
    private float incrementScale = 1f;
    private float gearRpmRate = 1f;
    private int shiftDipTicks;
    private boolean stalled;
    private boolean reverse;
    private float speedNorm;

    private VehicleRpm(VehicleEntity vehicle) {
        this.spec = VehiclePowertrain.specFor(vehicle);
        this.topKmh = VehiclePowertrain.topKmh(vehicle);
        this.rpm = this.rpmO = this.spec.idleRpm();
    }

    public static VehicleRpm of(VehicleEntity vehicle) {
        return LIVE.computeIfAbsent(vehicle, VehicleRpm::new);
    }

    public static void tickAll(Minecraft mc) {
        if (mc.level == null) {
            clear();
            return;
        }
        Set<VehicleEntity> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof VehicleEntity vehicle) || !AdvancedDriving.ground(vehicle)) continue;
            if (mc.player != null && vehicle.distanceToSqr(mc.player) > MAX_TRACK_DISTANCE_SQR) continue;
            seen.add(vehicle);
            var sample = of(vehicle);
            sample.update(vehicle);
            if (AdvancedDriving.isDriver(vehicle, mc.player)
                    && vehicle.computed().getEngineType() == com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType.TRACK) {
                // 只看有效转向输入。坡面履带受阻时偏航很小，发动机仍在承担负载。
                boolean pivot = vehicle.leftInputDown() != vehicle.rightInputDown()
                        && !vehicle.forwardInputDown() && !vehicle.backInputDown() && !VehiclePowertrain.braking(vehicle)
                        && DrivingState.manualSlot(vehicle) != Transmission.NEUTRAL;
                sample.rpm = sample.pivot.tick(sample.rpm, sample.spec.idleRpm(),
                        Math.min(sample.shiftRpm, sample.spec.maxRpm()), pivot,
                        VehiclePowertrain.signedMps(vehicle) * 3.6, AdvancedDriving.isActive());
            } else {
                sample.pivot.reset();
            }
        }
        LIVE.keySet().retainAll(seen);
    }

    public static void clear() {
        LIVE.clear();
    }

    private void update(VehicleEntity vehicle) {
        this.spec = VehiclePowertrain.specFor(vehicle);
        this.topKmh = VehiclePowertrain.topKmh(vehicle);
        this.power = VehiclePowertrain.throttle(vehicle);
        // 转速上升速度跟载具数据里的 Increment 挂钩，但只占 45% 权重：
        // 直接当乘数会把慢车（桑塔纳 Increment 0.008）压到 0.4 倍，
        // 结果所有挡位一起变慢、挡位之间的差异反而听不出来。
        float rawScale = Mth.clamp(
                VehiclePowertrain.increment(vehicle) / VehiclePowertrain.DEFAULT_INCREMENT, 0.35f, 2.0f);
        this.incrementScale = 0.55f + 0.45f * rawScale;
        double absKmh = Math.abs(VehiclePowertrain.signedMps(vehicle) * 3.6);
        this.speedNorm = Mth.clamp((float) (absKmh / Math.max(1.0, this.topKmh)), 0f, 1f);

        int previousKey = this.gearKey;
        this.gearKey = VehiclePowertrain.gearKey(vehicle);
        this.reverse = Transmission.reverse(this.gearKey);
        this.gear = Transmission.index(this.gearKey);
        var entry = VehicleGearTable.at(VehicleGearTable.of(vehicle, this.reverse), this.gear);
        this.gearRpmRate = entry.rpmRate();
        this.shiftRpm = entry.shiftRpm();
        boolean manualMode = DrivingState.manualSlot(vehicle) != Transmission.NONE;
        float pivot = VehiclePowertrain.pivotRpm(vehicle);
        // 原地转向那一 tick 服务端槽位可能还没从 N 翻到 1 挡，显示层直接按 1 挡处理
        int displayKey = pivot > 0f && gearKey < 0 ? 0 : gearKey;
        display.tick(displayKey, manualMode, absKmh, Math.abs(this.power));

        // 转向强度：用「车体每 tick 偏航角」判定，客户端自算，不依赖 SBW 内部字段
        float yaw = vehicle.getYRot();
        float deltaYaw = Float.isNaN(this.lastYaw) ? 0f : Math.abs(Mth.wrapDegrees(yaw - this.lastYaw));
        this.lastYaw = yaw;
        // 按当前转速归一化转向负载，只影响声音和仪表，不写回 SBW 转向控制
        float steerNorm = STEER_FULL_DEG_PER_TICK * Math.max(0.2f, Steering.steerSpeedFactor(this.spec, this.rpm));
        float steerTarget = Mth.clamp(deltaYaw / steerNorm, 0f, 1f);
        this.steer = Mth.lerp(STEER_SMOOTH, this.steer, steerTarget);

        // 换挡泄压（转速掉到怠速再爬）有两个触发源：
        //   ① 自动挡：HUD 会过一下 N，用 isUpshiftNeutral 判断
        //   ② 手动挡：HUD 直接显示目标挡、不再进 N，改用「刚换挡」的短计时窗口
        boolean neutralLabel = display.neutral();
        boolean shifted = this.gearKey != previousKey;

        if (manualMode && neutralLabel) {
            this.shiftDipTicks = 0;
        } else if (manualMode && shifted) {
            this.shiftDipTicks = SHIFT_DIP_TICKS;
        } else if (this.shiftDipTicks > 0) {
            this.shiftDipTicks--;
        }

        boolean idleDip = NEUTRAL_IDLE_DIP && (
                display.isUpshiftNeutral()
                        || (manualMode && this.shiftDipTicks > 0 && !this.reverse));

        if (idleDip) {
            this.recoverTicks = RECOVER_TICKS;
        } else if (this.recoverTicks > 0) {
            this.recoverTicks--;
        }

        float target;
        if (idleDip) {
            // 空挡转速 = 怠速 + 油门能抬起的那部分（踩油门会有轻微空转声）
            target = this.spec.idleRpm()
                    + Math.abs(this.power) * this.spec.throttleRpmBoost();
        } else {
            if (pivot > 0f) {
                // 简单模式履带原地转向：转向负载把转速顶到本挡最高转速，不再另扣 steer droop
                target = pivot;
            } else {
                target = VehiclePowertrain.instantRpm(vehicle);
                if (target > 0f) {
                    // 转向负载：满舵把怠速以上转速压掉 steerDroop（默认 15%）
                    target = applySteerLoad(target, this.steer);
                }
            }
        }

        // 熄火与恢复使用服务端已确认的状态。
        this.stalled = VehiclePowertrain.isStalled(vehicle);
        if (this.stalled) {
            target = 0f;
        }

        float lerp;
        if (idleDip) {
            lerp = RPM_LERP_NEUTRAL;
        } else if (neutralLabel) {
            // 降挡的 N：转速要"轰"上来，用换挡的快速插值，别慢慢爬
            lerp = RPM_LERP_SHIFT;
        } else if (this.recoverTicks > 0) {
            lerp = RPM_LERP_RECOVER;
        } else {
            // 非对称插值：往上冲得快（且挡位越低越快），往下掉得慢
            if (shifted) {
                lerp = RPM_LERP_SHIFT;
            } else if (target > this.rpm) {
                lerp = lerpUpForGear(this.gear);
            } else {
                lerp = RPM_LERP_DOWN;
            }
        }

        this.rpmO = this.rpm;
        if (this.stalled) {
            // 灭车：转速当拍归零，不再走 lerp —— 熄火就该是"瞬间停转"，不是慢慢滑下去
            this.rpm = 0f;
        } else {
            this.rpm = Mth.lerp(lerp, this.rpm, target);
        }
    }

    /** 转向只影响表现层的读数，物理和磨损继续使用瞬时转速。 */
    private float applySteerLoad(float rpm, float steer) {
        if (spec.steerDroop() <= 0f || steer <= 0f) return rpm;
        float s = Math.min(1f, steer);
        float idleDrop = spec.idleRpm() * IDLE_STEER_DROOP * s;
        float runningDrop = Math.max(0f, rpm - spec.idleRpm()) * spec.steerDroop() * s;
        return Math.max(spec.idleRpm() * (1f - IDLE_STEER_DROOP), rpm - idleDrop - runningDrop);
    }

    public float rpm() {
        return this.rpm;
    }

    public float rpmLerp(float partialTick) {
        return Mth.lerp(partialTick, this.rpmO, this.rpm);
    }

    private float lerpUpForGear(int gear) {
        int gears = Math.max(1, this.reverse ? this.spec.reverseGears() : this.spec.forwardGears());
        float gearNorm = Mth.clamp((float) Math.max(0, gear) / Math.max(1, gears - 1), 0f, 1f);
        float base = RPM_LERP_UP_LOW - (RPM_LERP_UP_LOW - RPM_LERP_UP_HIGH) * gearNorm;
        // 每挡自己的转速效率（JSON 的 gears[].rpm_rate）：越大，转速爬得越快
        float rpmRate = this.gearRpmRate;
        return Mth.clamp(base * this.incrementScale * rpmRate, RPM_LERP_UP_MIN, RPM_LERP_UP_MAX);
    }

    /** 是否处于熄火状态（转速 0、静音）。 */
    public boolean isStalled() {
        return this.stalled;
    }

    public float steer() {
        return this.steer;
    }

    public int slot() { return gearKey; }
    public float shiftRpm() { return shiftRpm; }
    public float power() { return power; }
    public String gearName() { return display.label(); }
    public float speedNorm() { return speedNorm; }
    public double topKmh() { return topKmh; }
    public PowertrainSpec spec() { return spec; }
}
