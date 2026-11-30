package com.redabysslucia.dragonrise_reforge.client.audio;

import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineInfo;
import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.init.ModSounds;
import com.redabysslucia.dragonrise_reforge.util.VehicleGearDisplay;
import com.redabysslucia.dragonrise_reforge.util.VehicleGearRatio;
import com.redabysslucia.dragonrise_reforge.util.VehiclePowertrain;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 地面载具的「发动机转速 + 音高」状态机（纯客户端，不参与物理、不发网络包）。
 *
 * <p>整条管线只有三个输入：载具的
 * {@code EngineInfo.MaxForwardSpeedRate}（顶速基准）、{@code getPower()}（油门）、
 * {@code getDeltaMovement()}（车速）；输出转速、挡位、音高、音量。
 *
 * <p>曲线定义全部在 {@link VehicleAudioSpec}（纯函数）里：
 * 每挡跨一段车速，档内转速 0→红线线性，换挡瞬间掉回 {@code max×i/(i+1)}。
 * 履带默认 1000（音高 0.8）~ 3000（音高 2.0）、6 前进挡 + 1 倒挡。
 *
 * <p>顶速 = {@code MaxForwardSpeedRate × 20 × 3.6 × 0.85}，档位边界按该顶速等分，
 * 所以每辆车（含换皮车）的换挡点自动跟着自己的最高速度走，不用逐个配。
 */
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
    /** 空挡转速地板的开关：false 时 N 挡沿用物理挡位转速（只剩 HUD 显示 N） */
    private static final boolean NEUTRAL_IDLE_DIP = true;
    /** 满舵判定：车体每 tick 偏航多少度算"打满方向"（坦克原地转约 1~2°/tick，取 1.2 让中等转向就近满舵） */
    private static final float STEER_FULL_DEG_PER_TICK = 1.2f;
    /** 转向强度的平滑系数（每 tick） */
    private static final float STEER_SMOOTH = 0.18f;
    /** 转向时的额外音量增益（满舵 +12%），让"吃力"也听得出来 */
    private static final float STEER_VOLUME_GAIN = 0.12f;

    /** 载具没配 EngineSoundVolume 时的兜底音量 */
    private static final float DEFAULT_VOLUME = 0.6f;

    private static final Map<Integer, VehicleRpm> LIVE = new HashMap<>();

    private final ResourceLocation vehicleId;
    private VehicleAudioSpec spec;
    private int specRevision = -1;
    private double topKmh = VehicleAudioSpec.FALLBACK_TOP_KMH;

    private float rpm;
    private float rpmO;
    private float signedKmh;
    private float power;
    private float lastYaw = Float.NaN;
    private float steer;
    private int gear;
    /** HUD 显示用的挡位文字（可能是 N） */
    private String gearLabel = "N";
    /** 刚出空挡的剩余 tick（用快速爬升的插值系数） */
    private int recoverTicks;
    /** 载具 EngineInfo.Increment 相对默认值(0.02)的倍数，用来缩放转速上升速度 */
    private float incrementScale = 1f;
    /** 当前挡位的转速效率（gears[].rpm_rate），默认 1 */
    private float gearRpmRate = 1f;
    /** 熄火：转速被拖到熄火线以下，发动机停转（无状态，每 tick 重算） */
    private boolean stalled;
    /** 换挡诊断开关（定位完改 false，避免刷日志） */
    private static final boolean DEBUG_SHIFTS = true;
    private boolean reverse;
    private float volume = DEFAULT_VOLUME;
    /** 音量基准（载具配置的 EngineSoundVolume），诊断用 */
    private float volumeBase = DEFAULT_VOLUME;
    private float speedNorm;

    @Nullable
    private SoundEvent sound;

    private VehicleRpm(VehicleEntity vehicle) {
        this.vehicleId = EntityType.getKey(vehicle.getType());
        this.refreshSpec(vehicle);
        this.rpm = this.spec.idleRpm();
        this.rpmO = this.rpm;
    }

    public static VehicleRpm of(VehicleEntity vehicle) {
        return LIVE.computeIfAbsent(vehicle.getId(), id -> new VehicleRpm(vehicle));
    }

    /** 每客户端 tick 推进所有地面载具（由 {@link VehicleRpmTicker} 调用）。 */
    public static void tickAll(Minecraft mc) {
        if (mc.level == null) {
            LIVE.clear();
            return;
        }
        Set<Integer> seen = new HashSet<>();
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof VehicleEntity vehicle)) continue;
            EngineType type = vehicle.computed().getEngineType();
            if (type != EngineType.TRACK && type != EngineType.WHEEL) continue;
            if (mc.player != null && vehicle.distanceToSqr(mc.player) > MAX_TRACK_DISTANCE_SQR) continue;
            seen.add(vehicle.getId());
            of(vehicle).update(vehicle);
        }
        LIVE.keySet().retainAll(seen);
    }

    public static void clear() {
        LIVE.clear();
    }

    public static int trackedCount() {
        return LIVE.size();
    }

    // ------------------------------------------------------------------ 每 tick

    private void update(VehicleEntity vehicle) {
        this.refreshSpec(vehicle);

        EngineType type = vehicle.computed().getEngineType();
        boolean tracked = type == EngineType.TRACK;

        this.power = Mth.clamp(vehicle.getPower(), -1.2f, 1.2f);
        // 转速上升速度跟载具数据里的 Increment 挂钩，但只占 45% 权重：
        // 直接当乘数会把慢车（桑塔纳 Increment 0.008）压到 0.4 倍，
        // 结果所有挡位一起变慢、挡位之间的差异反而听不出来。
        float rawScale = Mth.clamp(
                VehiclePowertrain.increment(vehicle) / VehiclePowertrain.DEFAULT_INCREMENT, 0.35f, 2.0f);
        this.incrementScale = 0.55f + 0.45f * rawScale;
        double mps = VehiclePowertrain.signedMps(vehicle);
        this.signedKmh = (float) (mps * 3.6);
        float absKmh = Math.abs(this.signedKmh);
        this.speedNorm = Mth.clamp((float) (absKmh / Math.max(1.0, this.topKmh)), 0f, 1f);

        // 方向与挡位都走 VehiclePowertrain，保证 HUD / 音效 / 顿挫 / 转向倍率用同一个判定
        // （其中挡位已包含"上坡降挡"：坡度越大挡位越低 → 同车速转速越高）
        this.reverse = VehiclePowertrain.isReverse(vehicle);

        int previousGear = this.gear;
        boolean previousReverse = this.reverse;
        this.gear = VehiclePowertrain.instantGear(vehicle);
        this.gearRpmRate = com.redabysslucia.dragonrise_reforge.util.VehicleGearTable
                .at(com.redabysslucia.dragonrise_reforge.util.VehicleGearTable.of(vehicle), this.gear)
                .rpmRate();
        if (this.gear != previousGear && DEBUG_SHIFTS) {
            float[] rs = VehicleGearRatio.of(vehicle);
            StringBuilder top = new StringBuilder();
            for (int i = 0; i < rs.length; i++) {
                if (i > 0) {
                    top.append(',');
                }
                top.append(String.format("%.1f", VehicleGearRatio.topSpeedOf(vehicle, i)));
            }
            com.redabysslucia.dragonrise_reforge.Dragonrise_reforge.LOGGER.info(
                    "[DR-SHIFT] id={} kmh={} {} -> {} top=[{}] k={} topKmh={}",
                    vehicle.getId(), String.format("%.2f", absKmh), previousGear + 1, this.gear + 1,
                    top,
                    String.format("%.2f", VehicleGearRatio.k(vehicle)),
                    String.format("%.1f", this.topKmh));
        }
        // 显示层单独一台状态机：换挡过程中显示 N，停住也显示 N（音效仍用上面的物理挡位）
        this.gearLabel = VehicleGearDisplay.name(vehicle);

        // 转向强度：用「车体每 tick 偏航角」判定，客户端自算，不依赖 SBW 内部字段
        float yaw = vehicle.getYRot();
        float deltaYaw = Float.isNaN(this.lastYaw) ? 0f : Math.abs(Mth.wrapDegrees(yaw - this.lastYaw));
        this.lastYaw = yaw;
        // 转向速度已被转速缩放，这里除掉倍率还原「打方向的意图」，否则会形成负反馈
        float steerNorm = STEER_FULL_DEG_PER_TICK * Math.max(0.2f, this.spec.steerSpeedFactor(this.rpm));
        float steerTarget = Mth.clamp(deltaYaw / steerNorm, 0f, 1f);
        this.steer = Mth.lerp(STEER_SMOOTH, this.steer, steerTarget);

        // 空挡分两种，音效表现完全不同：
        //   升挡 N（泄压）：转速掉到怠速再爬 —— 真车换挡的"呜—"
        //   降挡 N（换挡的一瞬）：只显示 N，转速照常被低挡拉高
        boolean neutralLabel = "N".equals(this.gearLabel);
        boolean idleDip = NEUTRAL_IDLE_DIP && neutralLabel
                && VehicleGearDisplay.isUpshiftNeutral(vehicle);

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
            // 必须跟 HUD / 物理用同一个函数：齿比模型 + 拖挡托底都在 instantRpm 里，
            // 这里再走旧的 rpmFor 就会出现"物理已经熄火、声音还在 3000 转"。
            target = VehiclePowertrain.instantRpm(vehicle);
            if (target > 0f) {
                // 转向负载：满舵把怠速以上的转速压掉 steerDroop（默认 35%）
                target = this.spec.applySteerLoad(target, this.steer);
            }
        }

        // ── 熄火判定：无状态，与服务端同一套条件 ──
        // 只要还挂在"拖不动"的挡上就立刻熄火；一降回合适的挡，转速目标立刻恢复 → 自动重新点火。
        this.stalled = VehiclePowertrain.isStalled(vehicle);
        if (this.stalled) {
            target = 0f;
        }

        boolean shifted = this.gear != previousGear || this.reverse != previousReverse;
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

        // 音量基准必须用「静态」的 EngineInfo.EngineSoundVolume，
        // 不能用 VehicleEntity#getEngineSoundVolume()：它对 Track 返回
        //   max(|POWER|, |1.4 × DELTA_ROT|) × EngineSoundVolume
        // 油门一小就趋近 0 —— 点着 W 把车速吊在 1 km/h 时 POWER ≈ 0.05，
        // 音量会被乘成 0.03 × 0.73 ≈ 0.02，等于静音。
        float base = staticVolume(vehicle);
        this.volumeBase = base;
        this.volume = this.stalled ? 0f
                : Math.min(1f, base * (0.85f + 0.15f * Mth.clamp(Math.abs(this.power), 0f, 1f))
                * (1f + STEER_VOLUME_GAIN * this.steer));

        this.sound = resolveSound(vehicle, tracked);
    }

    /**
     * 按载具 id 取 {@code EngineAudio} 覆盖值；没有就用该传动类型的默认参数。
     * 资源包重载后 {@link VehicleAudioSpecLoader#revision()} 会变，这里跟着重建。
     */
    private void refreshSpec(VehicleEntity vehicle) {
        if (this.spec != null && this.specRevision == VehicleAudioSpecLoader.revision()) {
            return;
        }
        boolean tracked = vehicle.computed().getEngineType() == EngineType.TRACK;
        VehicleAudioSpec custom = VehicleAudioSpecLoader.find(this.vehicleId);
        this.spec = custom != null ? custom : (tracked ? VehicleAudioSpec.TRACK : VehicleAudioSpec.WHEEL);
        this.specRevision = VehicleAudioSpecLoader.revision();
        this.topKmh = VehiclePowertrain.topKmh(vehicle);
    }

    /** 载具 JSON 里 {@code EngineInfo.EngineSoundVolume} 的静态值（不随油门缩放）；缺失时用默认值。 */
    private static float staticVolume(VehicleEntity vehicle) {
        EngineInfo info = vehicle.getEngineInfo();
        float volume = info != null ? info.getEngineSoundVolume() : 0f;
        return volume > 0.01f ? volume : DEFAULT_VOLUME;
    }

    @Nullable
    private SoundEvent resolveSound(VehicleEntity vehicle, boolean tracked) {
        String configured = this.spec.sound();
        if (configured != null) {
            SoundEvent event = ForgeRegistries.SOUND_EVENTS.getValue(ResourceLocation.tryParse(configured));
            if (event != null) {
                return event;
            }
        }
        if (tracked) {
            return ForgeRegistries.SOUND_EVENTS.getValue(
                    new ResourceLocation("dragonrise_reforge", "tank_engine_high"));
        }
        SoundEvent fromData = vehicle.getEngineSound();
        if (fromData != null) {
            return fromData;
        }
        SoundEvent own = ForgeRegistries.SOUND_EVENTS.getValue(
                new ResourceLocation("dragonrise_reforge", "wheel_loop1"));
        return own != null ? own : ModSounds.WHEEL_VEHICLE_STEP.get();
    }

    // ------------------------------------------------------------------ 查询

    public float rpm() {
        return this.rpm;
    }

    public float rpmLerp(float partialTick) {
        return Mth.lerp(partialTick, this.rpmO, this.rpm);
    }

    /** 播放用音高：由插值后的转速换算，避免每 tick 台阶式跳变。 */
    public float pitchLerp(float partialTick) {
        return this.spec.pitchFor(rpmLerp(partialTick));
    }

    public float pitch() {
        return this.spec.pitchFor(this.rpm);
    }

    public float volume() {
        return this.volume;
    }

    /** 转向强度 0~1（0 = 直行，1 = 满舵），诊断用。 */
    /**
     * 低挡转速上冲系数：1 挡 0.45、最高挡 0.18，
     * 再乘上载具自己的 {@code EngineInfo.Increment} 缩放（0.02 为 1.0 倍）。
     */
    private float lerpUpForGear(int gear) {
        int gears = Math.max(1, this.spec.forwardGears());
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

    /** 音量基准（载具配置值），用于诊断「为什么这辆车很轻」。 */
    public float volumeBase() {
        return this.volumeBase;
    }

    public float power() {
        return this.power;
    }

    public int gear() {
        return this.gear;
    }

    public boolean reverse() {
        return this.reverse;
    }

    /** HUD 用：换挡过渡与静止时显示 {@code N}，其余显示真实挡位。 */
    public String gearName() {
        return this.gearLabel;
    }

    public int forwardGearCount() {
        return this.spec.forwardGears();
    }

    public float speedNorm() {
        return this.speedNorm;
    }

    public double topKmh() {
        return this.topKmh;
    }

    public VehicleAudioSpec spec() {
        return this.spec;
    }

    @Nullable
    public SoundEvent sound() {
        return this.sound;
    }

    /** 行走系（履带/轮滚）层音高：跟车速，不跟发动机。 */
    public float movementPitch() {
        return Mth.lerp(this.speedNorm, 0.92f, 1.55f);
    }

    /** 行走系层音量增益：静止时归零，避免原地空转噪声。 */
    public float movementGain() {
        return Mth.clamp(this.speedNorm * 1.6f, 0f, 1f);
    }
}
