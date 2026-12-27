package com.redabysslucia.dragonrise_reforge.powertrain;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.physics.ground.GroundDriveKind;
import com.atsuishio.superbwarfare.physics.ground.GroundTransmissionInput;
import com.atsuishio.superbwarfare.physics.ground.GroundTransmissionOutput;
import com.atsuishio.superbwarfare.physics.ground.ResolvedGroundTransmissionSpec;
import com.google.common.collect.MapMaker;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import net.minecraft.world.entity.EntityType;

import java.util.Map;

/**
 * SBW 0.8.10 在游戏线程为每个物理车身生成独立规格，在 Spark 线程创建并推进变速箱。
 * 以规格对象身份关联两端。物理线程只读不可变驾驶快照，不持有或访问实体和世界。
 */
public final class GroundDrive {
    private static final Map<VehicleEntity, Body> BODIES = new MapMaker().weakKeys().makeMap();
    private static final Map<ResolvedGroundTransmissionSpec, Channel> CHANNELS =
            new MapMaker().weakKeys().makeMap();

    private GroundDrive() {}

    private record Body(ResolvedGroundTransmissionSpec spec, PowertrainSpec defaults, Channel channel) {}

    public static final class Channel {
        private final boolean tuneGrades;
        private volatile DrivingState command;
        private volatile GroundTransmissionOutput output;
        private volatile boolean powered;
        private volatile double motionSlope;

        private Channel(boolean tuneGrades) { this.tuneGrades = tuneGrades; }
        public boolean tuneGrades() { return tuneGrades; }
        public double motionSlope() { return motionSlope; }
        public DrivingState command() { return command; }

        public void publish(GroundTransmissionOutput output, boolean powered) {
            this.powered = powered;
            this.output = output;
        }
    }

    /** 在 SBW 将规格交给物理线程之前调用。重新装配的车身获得全新的通道。 */
    public static void bind(VehicleEntity vehicle, ResolvedGroundTransmissionSpec spec) {
        if (spec == null || !AdvancedDriving.ground(vehicle)) return;
        Channel channel = new Channel(spec.getDriveKind() != GroundDriveKind.ELECTRIC_DIRECT
                && Dragonrise_reforge.MODID.equals(EntityType.getKey(vehicle.getType()).getNamespace()));
        channel.command = DrivingState.get(vehicle);
        var defaults = VehiclePowertrain.defaultSpec(vehicle);
        var fallback = new PowertrainSpec((float) spec.getIdleRpm(), (float) spec.getRedlineRpm(),
                spec.getForwardGears().size(), spec.getReverseGears().size(),
                defaults.pitchIdle(), defaults.pitchMax(), defaults.throttleRpmBoost(),
                defaults.shiftDownRpm(), defaults.shiftDownRpmStep(), defaults.steerDroop(),
                defaults.steerSpeedFloor(), defaults.sound());
        BODIES.put(vehicle, new Body(spec, fallback, channel));
        CHANNELS.put(spec, channel);
    }

    /** 跨线程到达的换挡快照可能早于对应按键帧。旧帧不得在新挂入的挡位继续驱动。 */
    public static GroundTransmissionInput filter(GroundTransmissionInput input, int slot, boolean stalled,
                                                   GroundDriveKind driveKind) {
        if (slot == Transmission.NONE) return input;
        boolean neutral = stalled || slot == Transmission.NEUTRAL;
        double throttle = neutral || Transmission.reverse(slot) != (input.getThrottle() < 0) ? 0 : input.getThrottle();
        double steer = stalled || (neutral && driveKind == GroundDriveKind.TRACKED) ? 0 : input.getSteer();
        if (throttle == input.getThrottle() && steer == input.getSteer()) return input;
        return input.copy(throttle, steer, input.getBrake(), input.getPowered(), input.getForwardSpeedMps(),
                input.getForwardSlopeSin(), input.getGroundedFraction(), input.getDt());
    }

    public static Channel channel(ResolvedGroundTransmissionSpec spec) {
        return CHANNELS.get(spec);
    }

    /** 轮胎法线和车体前轴在匀坡上接近垂直，松油时的接触坡度可能为零。补充世界系实际下降角。 */
    static void sampleMotion(VehicleEntity vehicle) {
        Body body = BODIES.get(vehicle);
        if (body == null || !body.channel.tuneGrades) return;
        var velocity = vehicle.getDeltaMovement();
        double speed = velocity.horizontalDistance();
        body.channel.motionSlope = speed > 0.02 && velocity.y < 0 ? velocity.y / velocity.length() : 0;
    }

    static void command(VehicleEntity vehicle, DrivingState state) {
        Body body = BODIES.get(vehicle);
        if (body != null) body.channel.command = state;
    }

    static ResolvedGroundTransmissionSpec spec(VehicleEntity vehicle) {
        Body body = BODIES.get(vehicle);
        return body == null ? null : body.spec;
    }

    static PowertrainSpec defaults(VehicleEntity vehicle) {
        Body body = BODIES.get(vehicle);
        return body == null ? VehiclePowertrain.defaultSpec(vehicle) : body.defaults;
    }

    static GroundTransmissionOutput output(VehicleEntity vehicle) {
        Body body = BODIES.get(vehicle);
        return body == null ? null : body.channel.output;
    }

    /** 本地有动力解算时，读取同一子步的负载、转速和挡位。远端插值车可能没有通道。 */
    public static GroundTransmissionOutput runningOutput(VehicleEntity vehicle) {
        Body body = BODIES.get(vehicle);
        return body != null && body.channel.powered ? body.channel.output : null;
    }

    static boolean powered(VehicleEntity vehicle) {
        Body body = BODIES.get(vehicle);
        return body != null && body.channel.powered;
    }
}
