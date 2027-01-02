package com.redabysslucia.dragonrise_reforge.powertrain;

import com.redabysslucia.dragonrise_reforge.toolgun.Tuning;

import com.atsuishio.superbwarfare.api.physics.VehiclePhysicsApi;
import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.powertrain.DrivingState.Mode;
import kotlinx.serialization.json.JsonPrimitive;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;

/** SBW 实体适配层。物理、转向和客户端表现读取同一个已确认的挡位。 */
public final class VehiclePowertrain {
    private VehiclePowertrain() {}

    public static PowertrainSpec specFor(VehicleEntity vehicle) {
        var tuning = Tuning.of(vehicle);
        var raw = originalSpec(vehicle);
        return tuning == null ? raw : tuning.powertrain(raw);
    }

    public static PowertrainSpec originalSpec(VehicleEntity vehicle) {
        PowertrainSpec custom = PowertrainSpecLoader.find(EntityType.getKey(vehicle.getType()));
        return custom == null ? defaultSpec(vehicle) : custom;
    }

    static PowertrainSpec defaultSpec(VehicleEntity vehicle) {
        boolean tracked = vehicle.computed().getEngineType() == EngineType.TRACK;
        return tracked ? PowertrainSpec.TRACK : PowertrainSpec.WHEEL;
    }

    public static final float DEFAULT_INCREMENT = 0.02f;

    /** 地面引擎不再实例化 EngineInfo.Wheel/Track，统一从 SBW 已计算的 JSON 读取。 */
    public static float engineNumber(VehicleEntity vehicle, String key, float fallback) {
        var element = vehicle.computed().getEngineInfo().get(key);
        if (!(element instanceof JsonPrimitive value)) return fallback;
        try {
            float number = Float.parseFloat(value.getContent());
            return Float.isFinite(number) ? number : fallback;
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    public static float increment(VehicleEntity vehicle) {
        float value = engineNumber(vehicle, "Increment", DEFAULT_INCREMENT);
        return value > 0f ? value : DEFAULT_INCREMENT;
    }

    /** SBW 的地面载具不再维护通用 POWER。保留 N 挡和熄火时的原始踏板输入。 */
    public static float throttle(VehicleEntity vehicle) {
        if (!AdvancedDriving.ground(vehicle)) return vehicle.getPower();
        if (braking(vehicle) || vehicle.forwardInputDown() == vehicle.backInputDown()) return 0f;
        return vehicle.forwardInputDown() ? 1f : -1f;
    }

    public static boolean braking(VehicleEntity vehicle) {
        return vehicle.canGroundJump() ? vehicle.downInputDown() : vehicle.upInputDown();
    }

    public static boolean engineRunning(VehicleEntity vehicle) {
        if (!AdvancedDriving.ground(vehicle)) return Math.abs(vehicle.getPower()) > 0;
        if (vehicle.isWreck() || vehicle.getMainEngineDamaged() || vehicle.getActiveDriver() == null
                || (vehicle.hasEnergyStorage() && vehicle.getEnergy() <= 0)) return false;
        // 远端车只插值服务器姿态，不一定在本地执行动力求解。
        return vehicle.level().isClientSide || GroundDrive.powered(vehicle);
    }

    public static double reverseTopKmh(VehicleEntity vehicle) {
        return topKmh(vehicle, true);
    }

    public static double topKmh(VehicleEntity vehicle) {
        return topKmh(vehicle, false);
    }

    private static double topKmh(VehicleEntity vehicle, boolean reverse) {
        var spec = GroundDrive.spec(vehicle);
        if (spec != null) return (reverse ? spec.getMaxReverseSpeedMps() : spec.getMaxForwardSpeedMps()) * 3.6;
        // 新快照只在服务端装配刚体，客户端按同一份 EngineInfo 计算挡位表。
        float speed = engineNumber(vehicle, reverse ? "MaxReverseSpeed" : "MaxForwardSpeed", 0);
        if (speed > 0) return speed * 3.6;
        Double override = vehicle.getGroundTargetSpeedMps(reverse);
        if (override != null) return override * 3.6;
        float rate = reverse ? Math.abs(engineNumber(vehicle, "MaxBackwardSpeedRate", 0.1f))
                : engineNumber(vehicle, "MaxForwardSpeedRate", 0.2f);
        return Math.max(0.05, Math.min(4.0, rate)) * PowertrainSpec.RATE_TO_KMH;
    }

    /** SBW 刚体和客户端快照已使用米/秒，只有原版实体速度需要从格/刻换算。 */
    public static Vec3 velocityMps(VehicleEntity vehicle) {
        Vec3 velocity = VehiclePhysicsApi.getVelocityMps(vehicle);
        return velocity != null ? velocity : vehicle.getDeltaMovement().scale(20.0);
    }

    /** 沿车体水平前向投影，倒车为负，不把侧滑、悬挂跳动计入传动转速。 */
    public static double signedMps(VehicleEntity vehicle) {
        Vec3 velocity = velocityMps(vehicle);
        var forward = vehicle.getForwardDirection();
        return velocity.x * forward.x + velocity.z * forward.z;
    }

    public static boolean isReverse(VehicleEntity vehicle) {
        return Transmission.reverse(gearKey(vehicle));
    }

    /**
     * 当前坡度：垂直速度 / 水平速度（0.25 = 25% 的坡，下坡为负）。
     * 水平速度太小时返回 0，避免静止在斜坡上读出巨大值。
     */
    public static double slope(VehicleEntity vehicle) {
        Vec3 motion = velocityMps(vehicle);
        double horiz = motion.horizontalDistance();
        if (horiz < 0.4) {
            return 0.0;
        }
        return motion.y / horiz;
    }

    /** 方向和挡位由服务端一起选定，R1=-2、N=-1、1挡=0。 */
    public static int gearKey(VehicleEntity vehicle) {
        return slot(vehicle, DrivingState.get(vehicle));
    }

    private static int slot(VehicleEntity vehicle, DrivingState state) {
        return state == null ? Transmission.automaticSlot(vehicle, Transmission.NONE, 0) : state.slot();
    }

    public static int instantGear(VehicleEntity vehicle) {
        return Transmission.index(gearKey(vehicle));
    }

    /**
     * 简单（自动）模式履带车原地转向时的发动机转速：静止、零油门、打方向时，
     * 转向负载把发动机顶到当前挡位的最高转速（本挡 shift_rpm）。返回 0 表示不触发。
     */
    public static float pivotRpm(VehicleEntity vehicle) {
        if (!AdvancedDriving.ground(vehicle)) return 0f;
        if (vehicle.computed().getEngineType() != EngineType.TRACK) return 0f;
        DrivingState state = DrivingState.get(vehicle);
        if (state != null && state.mode() != Mode.AUTO) return 0f;
        if (isStalled(vehicle) || !engineRunning(vehicle)) return 0f;
        if (braking(vehicle) || Math.abs(throttle(vehicle)) > 0.15f) return 0f;
        if (Math.abs(signedMps(vehicle) * 3.6) >= 1.5f) return 0f;
        if (!vehicle.leftInputDown() && !vehicle.rightInputDown()) return 0f;
        int slot = gearKey(vehicle);
        // 刚按下方向键时仍可能处于 N，原地转向按 1 挡取上限。
        int gear = slot < 0 ? 0 : Transmission.index(slot);
        return Math.min(specFor(vehicle).maxRpm(),
                VehicleGearTable.at(VehicleGearTable.of(vehicle), gear).shiftRpm());
    }

    public static float instantRpm(VehicleEntity vehicle) {
        float pivot = pivotRpm(vehicle);
        if (pivot > 0f) return pivot;
        DrivingState state = DrivingState.get(vehicle);
        int slot = slot(vehicle, state);
        Mode mode = state == null ? Mode.AUTO : state.mode();
        PowertrainSpec spec = specFor(vehicle);
        float value = rpm(vehicle, spec, VehicleGearTable.of(vehicle, Transmission.reverse(slot)), slot, mode);
        return mode == Mode.AUTO ? Math.max(spec.idleRpm(), value) : value;
    }

    static float rpm(VehicleEntity vehicle, PowertrainSpec spec, VehicleGearTable.Entry[] table,
                     int slot, Mode mode) {
        float kmh = (float) Math.abs(signedMps(vehicle) * 3.6);
        return Engine.rpm(spec, table, slot, mode, kmh, Math.abs(throttle(vehicle)));
    }

    public static boolean isStalled(VehicleEntity vehicle) {
        var state = DrivingState.get(vehicle);
        return state != null && state.stalled();
    }
}
