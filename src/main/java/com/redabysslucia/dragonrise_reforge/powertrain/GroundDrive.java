package com.redabysslucia.dragonrise_reforge.powertrain;

import com.redabysslucia.dragonrise_reforge.toolgun.Tuning;

import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.physics.ground.GroundDriveConfig;
import com.atsuishio.superbwarfare.physics.ground.GroundDriveInput;
import com.atsuishio.superbwarfare.physics.ground.GroundDriveOutput;
import com.google.common.collect.MapMaker;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import net.minecraft.world.entity.EntityType;

import java.util.Map;

/**
 * SBW 为每个物理车身生成独立的动力配置，按对象身份关联游戏和 Spark 线程。
 * 子步只读不可变驾驶快照，不持有实体和世界。
 */
public final class GroundDrive {
    private static final Map<VehicleEntity, Body> BODIES = new MapMaker().weakKeys().makeMap();
    private static final Map<GroundDriveConfig, Channel> CHANNELS = new MapMaker().weakKeys().makeMap();

    private GroundDrive() {}

    private record Body(GroundDriveConfig spec, Channel channel) {}

    public record Command(int slot, boolean manual, boolean stalled, boolean canReverse,
                          double speedLimit, double steeringScale, double motionSlope) {
        public boolean disconnected() { return manual && (stalled || slot == Transmission.NEUTRAL); }
    }

    public static final class Channel {
        private final boolean tuneGrades;
        private double coast = 1, turnLoss, highSpeed;
        private volatile Command command;
        public GroundDriveOutput adjust(GroundDriveInput in, GroundDriveOutput tx) {
            if (coast == 1 && turnLoss == 0 && highSpeed == 0) return tx;
            double scale = 1 - highSpeed * Math.min(1,Math.abs(in.getForwardSpeedMps()) / 20);
            double force = tx.getDriveForceN() * (1 - turnLoss * Math.abs(tx.getSteering()));
            return tx.copy(tx.getTargetSpeedMps(),force,tx.getPivotSpeedMps(),tx.getBrakeDecelMps2(),
                    tx.getEffectiveThrottle(),tx.getSteering()*scale,tx.getReversingBrake(),
                    tx.getEngineBrakeForceN()*coast,tx.getSteerAgilityScale(),tx.getEngineLoad(),
                    tx.getEngineRev(),tx.getFlooding(),tx.getFlooded(),tx.getWaterForceN(),
                    tx.getWaterSteer(),tx.getClimb(),tx.getBrakeStrength());
        }
        private volatile GroundDriveOutput output;
        private volatile double slope;
        private volatile boolean holdUpshift;
        private volatile boolean powered;

        private Channel(boolean tuneGrades) { this.tuneGrades = tuneGrades; }
        public boolean tuneGrades() { return tuneGrades; }
        public Command command() { return command; }

        public void publish(GroundDriveOutput output, boolean powered, double slope, boolean holdUpshift) {
            this.powered = powered && !output.getFlooded();
            this.slope = slope;
            this.holdUpshift = holdUpshift;
            this.output = output;
        }
    }

    /** 重新装配的车身获得全新的通道。 */
    public static void bind(VehicleEntity vehicle, GroundDriveConfig spec) {
        if (spec == null || !AdvancedDriving.ground(vehicle)) return;
        Channel channel = new Channel(vehicle.computed().getEngineType() != EngineType.WHEELCHAIR
                && Dragonrise_reforge.MODID.equals(EntityType.getKey(vehicle.getType()).getNamespace()));
        channel.coast = Tuning.read(vehicle,"e.coast",1);
        channel.turnLoss = Tuning.read(vehicle,"e.turnLoss",0);
        channel.highSpeed = Tuning.read(vehicle,"e.highSpeed",0);
        BODIES.put(vehicle, new Body(spec, channel));
        CHANNELS.put(spec, channel);
        command(vehicle, DrivingState.get(vehicle));
    }

    /** 跨线程到达的换挡快照可能早于对应按键帧。旧帧不得在新挂入的挡位继续驱动。 */
    public static GroundDriveInput filter(GroundDriveInput input, Command command, boolean tracked) {
        if (command == null) return input;
        double throttle = input.getThrottle();
        if ((throttle < 0 && !command.canReverse) || (command.manual &&
                Clutch.drive(command.slot, DrivingState.Mode.MANUAL, command.stalled, throttle < 0) != Clutch.Drive.ENGAGED)) {
            throttle = 0;
        }
        double steer = command.stalled || (tracked && command.disconnected())
                ? 0 : input.getSteer() * command.steeringScale;
        if (throttle == input.getThrottle() && steer == input.getSteer()) return input;
        return input.copy(throttle, steer, input.getBrake(), input.getPowered(), input.getForwardSpeedMps(),
                input.getForwardSlopeSin(), input.getGroundedFraction(), input.getDt(), input.getWater(),
                input.getGroundSupport(), input.getGripLimitN(), input.getStepContact(), input.getParkingBrake());
    }

    public static Channel channel(GroundDriveConfig spec) {
        return CHANNELS.get(spec);
    }

    /** 转速和坡度会在持续按住方向键期间改变，不能只在收包时更新。 */
    static void sampleMotion(VehicleEntity vehicle) {
        var state = DrivingState.get(vehicle);
        if (state != null) command(vehicle, state);
    }

    static void command(VehicleEntity vehicle, DrivingState state) {
        Body body = BODIES.get(vehicle);
        if (body == null) return;
        if (state == null) {
            body.channel.command = null;
            return;
        }
        var spec = VehiclePowertrain.specFor(vehicle);
        int slot = state.slot();
        boolean manual = state.mode() != DrivingState.Mode.AUTO;
        double limit = Double.POSITIVE_INFINITY;
        if (!state.stalled() && slot != Transmission.NEUTRAL) {
            var table = VehicleGearTable.of(vehicle, Transmission.reverse(slot));
            limit = spec.maxRpm() / VehicleGearTable.at(table, Transmission.index(slot)).rpmPerKmh() / 3.6;
        }
        var velocity = VehiclePowertrain.velocityMps(vehicle);
        double slope = velocity.horizontalDistance() > 0.4 && velocity.y < 0 ? velocity.y / velocity.length() : 0;
        body.channel.command = new Command(slot, manual, state.stalled(), spec.reverseGears() > 0,
                limit, Steering.demand(vehicle, 1), slope);
    }

    public static void unbind(VehicleEntity v) { BODIES.remove(v); }

    static GroundDriveConfig spec(VehicleEntity vehicle) {
        Body body = BODIES.get(vehicle);
        return body == null ? null : body.spec;
    }

    static double selectionSlope(VehicleEntity vehicle) {
        Body body = BODIES.get(vehicle);
        return body != null && body.channel.tuneGrades ? body.channel.slope : VehiclePowertrain.slope(vehicle);
    }

    static boolean holdUpshift(VehicleEntity vehicle) {
        Body body = BODIES.get(vehicle);
        return body != null && body.channel.holdUpshift;
    }

    static GroundDriveOutput runningOutput(VehicleEntity vehicle) {
        Body body = BODIES.get(vehicle);
        return body != null && body.channel.powered ? body.channel.output : null;
    }

    static boolean powered(VehicleEntity vehicle) {
        Body body = BODIES.get(vehicle);
        return body != null && body.channel.powered;
    }
}
